#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <arpa/inet.h>
#include <cerrno>
#include <cstdint>
#include <cstring>
#include <deque>
#include <fcntl.h>
#include <memory>
#include <mutex>
#include <netinet/in.h>
#include <netinet/tcp.h>
#include <sys/epoll.h>
#include <sys/eventfd.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>
#include <unordered_map>
#include <unordered_set>
#include <vector>

extern "C" {
#include "lwip/icmp.h"
#include "lwip/icmp6.h"
#include "lwip/inet_chksum.h"
#include "lwip/init.h"
#include "lwip/ip.h"
#include "lwip/ip4_frag.h"
#include "lwip/ip6.h"
#include "lwip/ip6_frag.h"
#include "lwip/nd6.h"
#include "lwip/netif.h"
#include "lwip/pbuf.h"
#include "lwip/priv/tcp_priv.h"
#include "lwip/prot/icmp.h"
#include "lwip/prot/icmp6.h"
#include "lwip/prot/ip4.h"
#include "lwip/prot/ip6.h"
#include "lwip/prot/udp.h"
#include "lwip/tcp.h"
#include "lwip/udp.h"
}

#define LOG_TAG "SpeedVpnNative"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#ifdef NDEBUG
#define LOGI(...) ((void)0)
#else
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#endif

namespace {

constexpr int MAX_EPOLL_EVENTS = 64;
constexpr size_t MAX_TCP_TX_QUEUE_BYTES = 256 * 1024;
constexpr size_t MAX_UDP_RX_QUEUE_PACKETS = 64;
constexpr size_t MAX_TUN_TX_QUEUE_PACKETS = 256;
constexpr int64_t UDP_IDLE_TIMEOUT_NS = 60LL * 1000LL * 1000LL * 1000LL;
constexpr int64_t TCP_TIMER_INTERVAL_NS = 250LL * 1000LL * 1000LL;
constexpr int64_t SLOW_TIMER_INTERVAL_NS = 1000LL * 1000LL * 1000LL;

int64_t monotonic_ns() {
    struct timespec ts {};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1000000000LL + static_cast<int64_t>(ts.tv_nsec);
}

class TokenBucket {
public:
    explicit TokenBucket(uint64_t rate_bps = 0, int64_t burst_ms = 40)
        : rate_bps_(rate_bps), burst_ms_(burst_ms) {
        capacity_ = compute_capacity(rate_bps_);
        tokens_ = (rate_bps_ == 0) ? capacity_ : std::min(capacity_, INITIAL_BURST_CAP_BYTES);
        last_refill_ns_ = monotonic_ns();
    }

    void update_rate(uint64_t new_rate_bps, int64_t now_ns) {
        refill(now_ns);
        uint64_t old_rate = rate_bps_;
        rate_bps_ = new_rate_bps;
        capacity_ = compute_capacity(rate_bps_);
        if (rate_bps_ == 0) {
            tokens_ = capacity_;
        } else if (old_rate == 0) {
            tokens_ = std::min(capacity_, INITIAL_BURST_CAP_BYTES);
        } else if (tokens_ > capacity_) {
            tokens_ = capacity_;
        }
    }

    uint64_t rate_bps() const { return rate_bps_; }

    size_t capacity_bytes() const { return static_cast<size_t>(capacity_); }

    size_t min_pacing_bytes() const {
        if (rate_bps_ == 0) return 1;
        // Low rates (<= 1 Mbps): keep tight ~25ms cadence in [512 B, 1500 B] for exact low-rate shaping.
        // Medium/high rates (> 1 Mbps): scale to ~20ms cadence up to 12 KB so epoll wakes ~50 Hz instead of 1000 Hz.
        uint64_t target = (rate_bps_ <= 125000ULL)
            ? std::clamp<uint64_t>(rate_bps_ / 40ULL, 512ULL, 1500ULL)
            : std::clamp<uint64_t>(rate_bps_ / 50ULL, 1500ULL, 12000ULL);
        uint64_t cap = static_cast<uint64_t>(capacity_);
        if (cap > 0 && target > cap) target = cap;
        return static_cast<size_t>(target);
    }

    size_t available_bytes(int64_t now_ns) {
        if (rate_bps_ == 0) return SIZE_MAX;
        refill(now_ns);
        return tokens_ >= 1.0 ? static_cast<size_t>(tokens_) : 0;
    }

    size_t try_consume(size_t requested, int64_t now_ns) {
        if (requested == 0) return 0;
        if (rate_bps_ == 0) return requested;

        refill(now_ns);
        if (tokens_ < 1.0) return 0;

        size_t avail = static_cast<size_t>(tokens_);
        size_t granted = avail < requested ? avail : requested;
        tokens_ -= static_cast<double>(granted);
        return granted;
    }

    bool try_consume_exact(size_t requested, int64_t now_ns) {
        if (requested == 0 || rate_bps_ == 0) return true;
        refill(now_ns);
        if (tokens_ >= static_cast<double>(requested)) {
            tokens_ -= static_cast<double>(requested);
            return true;
        }
        return false;
    }

    void refund(size_t bytes) {
        if (rate_bps_ == 0 || bytes == 0) return;
        tokens_ += static_cast<double>(bytes);
        if (tokens_ > capacity_) tokens_ = capacity_;
    }

    int64_t nanos_until_available(int64_t now_ns, size_t min_bytes = 1) {
        if (rate_bps_ == 0) return 0;
        refill(now_ns);
        double deficit = static_cast<double>(min_bytes) - tokens_;
        if (deficit <= 0.0) return 0;
        double ns = (deficit / static_cast<double>(rate_bps_)) * 1e9;
        return ns < 1.0 ? 1 : static_cast<int64_t>(ns);
    }

private:
    static constexpr double MIN_BURST_BYTES = 3072.0; // 2x MTU so full UDP datagrams never deadlock
    static constexpr double INITIAL_BURST_CAP_BYTES = 3072.0;

    double compute_capacity(uint64_t rate_bps) const {
        if (rate_bps == 0) return 1e15;
        double burst = (static_cast<double>(rate_bps) * static_cast<double>(burst_ms_)) / 1000.0;
        return burst < MIN_BURST_BYTES ? MIN_BURST_BYTES : burst;
    }

    void refill(int64_t now_ns) {
        // Strict monotonic guard: never rewind last_refill_ns_ on older timestamps
        if (now_ns <= last_refill_ns_) return;
        int64_t elapsed = now_ns - last_refill_ns_;
        last_refill_ns_ = now_ns;
        if (rate_bps_ == 0) return;
        double added = (static_cast<double>(elapsed) / 1e9) * static_cast<double>(rate_bps_);
        tokens_ += added;
        if (tokens_ > capacity_) tokens_ = capacity_;
    }

    uint64_t rate_bps_ = 0;
    int64_t burst_ms_ = 40;
    double capacity_ = 1e15;
    double tokens_ = 1e15;
    int64_t last_refill_ns_ = 0;
};

constexpr size_t TCP_MSS_BYTES = 1460;
constexpr size_t MIN_TCP_SNDBUF_SPACE = 1360; // Safe floor for MTU 1420 IPv4/IPv6

inline size_t tcp_header_bytes(bool is_v6) {
    return is_v6 ? 60 : 40;
}

inline size_t udp_header_bytes(bool is_v6) {
    return is_v6 ? 48 : 28;
}

inline size_t tcp_wire_bytes(size_t payload_bytes, bool is_v6) {
    if (payload_bytes == 0) return 0;
    const size_t hdr = tcp_header_bytes(is_v6);
    const size_t segs = (payload_bytes + TCP_MSS_BYTES - 1) / TCP_MSS_BYTES;
    return payload_bytes + segs * hdr;
}

inline size_t tcp_payload_for_wire_budget(size_t wire_budget, bool is_v6) {
    const size_t hdr = tcp_header_bytes(is_v6);
    if (wire_budget <= hdr) return 0;
    const size_t wire_seg = TCP_MSS_BYTES + hdr;
    const size_t full_segs = wire_budget / wire_seg;
    const size_t rem = wire_budget % wire_seg;
    return full_segs * TCP_MSS_BYTES + (rem > hdr ? (rem - hdr) : 0);
}

struct BucketPair {
    TokenBucket dl;
    TokenBucket ul;
};

class LinearByteQueue {
public:
    bool empty() const { return head_ >= buf_.size(); }
    size_t size() const { return buf_.size() - head_; }
    const uint8_t *data() const { return buf_.data() + head_; }

    void append(const uint8_t *src, size_t len) {
        if (len == 0) return;
        if (head_ > 0 && head_ == buf_.size()) {
            buf_.clear();
            head_ = 0;
        }
        buf_.insert(buf_.end(), src, src + len);
    }

    void consume(size_t n) {
        if (n >= size()) {
            buf_.clear();
            head_ = 0;
            if (buf_.capacity() > 65536) {
                buf_.shrink_to_fit();
            }
            return;
        }
        head_ += n;
        if (head_ >= 16384 && head_ * 2 >= buf_.size()) {
            size_t rem = buf_.size() - head_;
            std::memmove(buf_.data(), buf_.data() + head_, rem);
            buf_.resize(rem);
            head_ = 0;
        }
    }

private:
    std::vector<uint8_t> buf_;
    size_t head_ = 0;
};

struct UidCacheKey {
    int32_t proto = 0;
    u16_t src_port = 0;
    u16_t dst_port = 0;
    uint32_t dst_ip_hash = 0;

    bool operator==(const UidCacheKey &other) const {
        return proto == other.proto &&
               src_port == other.src_port &&
               dst_port == other.dst_port &&
               dst_ip_hash == other.dst_ip_hash;
    }
};

struct UidCacheKeyHash {
    size_t operator()(const UidCacheKey &k) const noexcept {
        uint64_t v = (static_cast<uint64_t>(static_cast<uint16_t>(k.proto)) << 48) |
                     (static_cast<uint64_t>(k.src_port) << 32) |
                     (static_cast<uint64_t>(k.dst_port) << 16) |
                     static_cast<uint64_t>(k.dst_ip_hash & 0xFFFFu);
        uint64_t h = v ^ (static_cast<uint64_t>(k.dst_ip_hash) * 0x9e3779b97f4a7c15ULL);
        return static_cast<size_t>(h);
    }
};

struct UidCacheEntry {
    int32_t uid = -1;
    int64_t expires_ns = 0;
};

constexpr int64_t UID_CACHE_TTL_NS = 2LL * 1000LL * 1000LL * 1000LL;
constexpr size_t MAX_UID_CACHE_ENTRIES = 128;

inline uint32_t hash_ip_addr(const ip_addr_t *ip) {
    if (!ip) return 0u;
    if (IP_IS_V4(ip)) {
        return ip_2_ip4(ip)->addr;
    }
    if (IP_IS_V6(ip)) {
        const auto *a = ip_2_ip6(ip)->addr;
        return a[0] ^ a[1] ^ a[2] ^ a[3];
    }
    return 0u;
}

inline bool has_tcp_snd_space(struct tcp_pcb *pcb) {
    return pcb != nullptr &&
           tcp_sndbuf(pcb) >= MIN_TCP_SNDBUF_SPACE &&
           tcp_sndqueuelen(pcb) < (TCP_SND_QUEUELEN - 4);
}

struct EpollTag {
    enum class Kind { TUN, WAKE, TCP, UDP };
    Kind kind;
    void *ptr;
};

struct VpnEngineContext;

struct TcpSession {
    VpnEngineContext *ctx = nullptr;
    struct tcp_pcb *pcb = nullptr;
    int sock_fd = -1;
    EpollTag tag{EpollTag::Kind::TCP, this};
    int32_t uid = -1;
    bool is_ipv6 = false;
    bool connecting = false;
    bool local_fin_received = false;
    bool remote_eof_received = false;
    bool shutdown_wr_sent = false;
    bool closed = false;
    bool rx_epoll_enabled = false;
    bool tx_epoll_enabled = false;
    uint32_t current_events = 0;
    LinearByteQueue tx_queue;
    LinearByteQueue rx_queue;
    size_t unacked_local_bytes = 0;
    int64_t created_ns = 0;
};

struct UdpPacket {
    std::vector<uint8_t> data;
    ip_addr_t addr{};
    u16_t port = 0;
};

struct UdpSession {
    VpnEngineContext *ctx = nullptr;
    struct udp_pcb *pcb = nullptr;
    int sock_fd = -1;
    EpollTag tag{EpollTag::Kind::UDP, this};
    bool is_ipv6 = false;
    int32_t uid = -1;
    bool closed = false;
    int64_t last_active_ns = 0;
    std::deque<UdpPacket> tx_queue;
};

struct UidTrafficEntry {
    int32_t uid = -1;
    uint64_t rx_bytes = 0;
    uint64_t tx_bytes = 0;
};

constexpr int64_t UID_STATS_PUBLISH_INTERVAL_NS = 400LL * 1000LL * 1000LL;

struct RuntimeConfig {
    uint64_t global_dl_bps = 0;
    uint64_t global_ul_bps = 0;
    bool block_quic_udp443 = false;
    std::unordered_map<int32_t, std::pair<uint64_t, uint64_t>> per_uid_limits;
    uint64_t version = 1;
};

struct VpnEngineContext {
    JavaVM *jvm = nullptr;
    jobject callback_global = nullptr;
    jmethodID protect_socket_mid = nullptr;
    jmethodID resolve_uid_mid = nullptr;

    std::atomic<bool> stop_requested{false};
    std::atomic<bool> reset_connections_pending{false};
    bool fatal_error = false;
    int wake_fd = -1;
    int epoll_fd = -1;
    int tun_fd = -1;
    uint16_t mtu = 1500;

    std::mutex config_mutex;
    RuntimeConfig desired_config;
    uint64_t applied_config_version = 0;

    BucketPair global_buckets;
    std::unordered_map<int32_t, BucketPair> uid_buckets;
    std::unordered_set<int32_t> blocked_uids;
    bool global_blocked = false;
    bool block_quic_udp443 = false;
    bool has_per_uid_rules = false;

    struct netif tun_netif{};
    struct tcp_pcb *tcp_listener = nullptr;
    struct udp_pcb *udp_listener = nullptr;

    EpollTag tun_tag{EpollTag::Kind::TUN, nullptr};
    EpollTag wake_tag{EpollTag::Kind::WAKE, nullptr};

    std::deque<std::vector<uint8_t>> tun_tx_queue;
    bool tun_tx_epoll_enabled = false;

    std::unordered_set<TcpSession *> tcp_sessions;
    std::unordered_set<UdpSession *> udp_sessions;
    std::vector<TcpSession *> pending_tcp_delete;
    std::vector<UdpSession *> pending_udp_delete;
    std::vector<TcpSession *> scratch_tcp;
    std::vector<UdpSession *> scratch_udp;
    std::unordered_map<UidCacheKey, UidCacheEntry, UidCacheKeyHash> uid_cache;
    size_t tcp_rr_cursor = 0;

    std::atomic<uint64_t> total_rx_bytes{0};
    std::atomic<uint64_t> total_tx_bytes{0};
    std::atomic<uint32_t> active_tcp_count{0};
    std::atomic<uint32_t> active_udp_count{0};
    std::atomic<uint64_t> dropped_udp_packets{0};

    // Session-wide lock-free UID byte accounting (Android 10+) + demand-driven JNI publishing
    std::atomic<bool> track_session_uids{false};
    std::atomic<bool> monitor_uid_traffic{false};
    std::atomic<bool> uid_backfill_pending{false};
    std::unordered_map<int32_t, std::pair<uint64_t, uint64_t>> uid_traffic;
    bool uid_traffic_dirty = false;
    int64_t last_uid_publish_ns = 0;
    std::mutex uid_stats_mutex;
    std::vector<UidTrafficEntry> published_uid_stats;
    uint8_t io_scratch_buf[65536]{};
};

// Forward declarations
void close_tcp_session(TcpSession *s, bool abort_pcb);
void close_udp_session(UdpSession *s);
void update_tcp_epoll(TcpSession *s);
void drain_tcp_tx(TcpSession *s);
void drain_tcp_rx(TcpSession *s);
BucketPair &buckets_for_uid(VpnEngineContext *ctx, int32_t uid);
void flush_pending_deletes(VpnEngineContext *ctx);

constexpr uint64_t BLOCKED_RATE_SENTINEL_BPS = 1ULL;

inline void record_uid_rx(VpnEngineContext *ctx, int32_t uid, uint64_t bytes) {
    if (uid < 0 || bytes == 0) return;
    if (!ctx->track_session_uids.load(std::memory_order_relaxed) &&
        !ctx->monitor_uid_traffic.load(std::memory_order_relaxed)) return;
    ctx->uid_traffic[uid].first += bytes;
    ctx->uid_traffic_dirty = true;
}

inline void record_uid_tx(VpnEngineContext *ctx, int32_t uid, uint64_t bytes) {
    if (uid < 0 || bytes == 0) return;
    if (!ctx->track_session_uids.load(std::memory_order_relaxed) &&
        !ctx->monitor_uid_traffic.load(std::memory_order_relaxed)) return;
    ctx->uid_traffic[uid].second += bytes;
    ctx->uid_traffic_dirty = true;
}

bool is_uid_blocked(VpnEngineContext *ctx, int32_t uid) {
    if (uid >= 0) {
        if (ctx->blocked_uids.find(uid) != ctx->blocked_uids.end()) {
            return true;
        }
        if (ctx->uid_buckets.find(uid) != ctx->uid_buckets.end()) {
            return false; // Explicit per-app cap or Unlimited override wins over global cut
        }
    }
    return ctx->global_blocked;
}

inline bool is_dns_allowed_during_global_block(VpnEngineContext *ctx, int32_t uid, u16_t dst_port) {
    return dst_port == 53 &&
           ctx->global_blocked &&
           !ctx->uid_buckets.empty() &&
           (uid < 0 || ctx->blocked_uids.find(uid) == ctx->blocked_uids.end());
}

bool should_block_quic(VpnEngineContext *ctx, int32_t uid) {
    if (!ctx->block_quic_udp443) return false;
    BucketPair &bp = buckets_for_uid(ctx, uid);
    // Do NOT drop QUIC UDP:443 for apps or global sessions running Unlimited (0)
    return bp.dl.rate_bps() > 0 || bp.ul.rate_bps() > 0;
}

// Forward-declare enqueue_tun_packet for RFC-compliant ICMP Port Unreachable builder
err_t enqueue_tun_packet(VpnEngineContext *ctx, struct pbuf *p);

void send_icmp_port_unreachable(VpnEngineContext *ctx, struct pbuf *p) {
    if (!ctx || !p) return;
    struct netif *inp = ip_current_netif();
    const ip_addr_t *dest_addr = ip_current_dest_addr();
    if (!inp || !dest_addr) return;
    if (ip_addr_isbroadcast(dest_addr, inp) || ip_addr_ismulticast(dest_addr)) return;

    // Move payload back to IP header so we can quote the original IP header + first 8+ bytes
    const s16_t hdr_back = static_cast<s16_t>(ip_current_header_tot_len() + UDP_HLEN);
    if (pbuf_header_force(p, hdr_back) != 0) return;

    if (!ip_current_is_v6()) {
        const u16_t quote_len = std::min<u16_t>(
            p->tot_len,
            static_cast<u16_t>(ip_current_header_tot_len() + 8)
        );
        const u16_t total_len = static_cast<u16_t>(IP_HLEN + sizeof(struct icmp_hdr) + quote_len);
        struct pbuf *reply = pbuf_alloc(PBUF_RAW, total_len, PBUF_RAM);
        if (!reply) return;

        auto *raw = static_cast<uint8_t *>(reply->payload);
        std::memset(raw, 0, total_len);
        auto *iphdr = reinterpret_cast<struct ip_hdr *>(raw);
        IPH_VHL_SET(iphdr, 4, IP_HLEN / 4);
        IPH_TOS_SET(iphdr, 0);
        IPH_LEN_SET(iphdr, lwip_htons(total_len));
        IPH_ID_SET(iphdr, 0);
        IPH_OFFSET_SET(iphdr, 0);
        IPH_TTL_SET(iphdr, 64);
        IPH_PROTO_SET(iphdr, IP_PROTO_ICMP);
        ip4_addr_copy(iphdr->src, *ip4_current_dest_addr());
        ip4_addr_copy(iphdr->dest, *ip4_current_src_addr());
        IPH_CHKSUM_SET(iphdr, 0);
        IPH_CHKSUM_SET(iphdr, inet_chksum(iphdr, IP_HLEN));

        auto *icmphdr = reinterpret_cast<struct icmp_hdr *>(raw + IP_HLEN);
        icmphdr->type = ICMP_DUR;
        icmphdr->code = ICMP_DUR_PORT;
        icmphdr->data = 0;
        pbuf_copy_partial(p, raw + IP_HLEN + sizeof(struct icmp_hdr), quote_len, 0);
        icmphdr->chksum = 0;
        icmphdr->chksum = inet_chksum(icmphdr, static_cast<u16_t>(sizeof(struct icmp_hdr) + quote_len));

        enqueue_tun_packet(ctx, reply);
        pbuf_free(reply);
    } else {
        const u16_t max_quote = static_cast<u16_t>(IP6_MIN_MTU_LENGTH - IP6_HLEN - sizeof(struct icmp6_hdr));
        const u16_t quote_len = std::min<u16_t>(p->tot_len, max_quote);
        const u16_t icmp6_len = static_cast<u16_t>(sizeof(struct icmp6_hdr) + quote_len);
        const u16_t total_len = static_cast<u16_t>(IP6_HLEN + icmp6_len);
        struct pbuf *reply = pbuf_alloc(PBUF_RAW, total_len, PBUF_RAM);
        if (!reply) return;

        auto *raw = static_cast<uint8_t *>(reply->payload);
        std::memset(raw, 0, total_len);
        auto *ip6hdr = reinterpret_cast<struct ip6_hdr *>(raw);
        IP6H_VTCFL_SET(ip6hdr, 6, 0, 0);
        IP6H_PLEN_SET(ip6hdr, icmp6_len);
        IP6H_NEXTH_SET(ip6hdr, IP6_NEXTH_ICMP6);
        IP6H_HOPLIM_SET(ip6hdr, 64);
        ip6_addr_t src6, dst6;
        ip6_addr_copy(src6, *ip6_current_dest_addr());
        ip6_addr_copy(dst6, *ip6_current_src_addr());
        ip6_addr_copy_to_packed(ip6hdr->src, src6);
        ip6_addr_copy_to_packed(ip6hdr->dest, dst6);

        auto *icmp6hdr = reinterpret_cast<struct icmp6_hdr *>(raw + IP6_HLEN);
        icmp6hdr->type = ICMP6_TYPE_DUR;
        icmp6hdr->code = ICMP6_DUR_PORT;
        icmp6hdr->data = 0;
        pbuf_copy_partial(p, raw + IP6_HLEN + sizeof(struct icmp6_hdr), quote_len, 0);

        struct pbuf icmp_view{};
        icmp_view.next = nullptr;
        icmp_view.payload = raw + IP6_HLEN;
        icmp_view.tot_len = icmp6_len;
        icmp_view.len = icmp6_len;
        icmp_view.ref = 1;
        icmp6hdr->chksum = 0;
        icmp6hdr->chksum = ip6_chksum_pseudo(&icmp_view, IP6_NEXTH_ICMP6, icmp6_len, &src6, &dst6);

        enqueue_tun_packet(ctx, reply);
        pbuf_free(reply);
    }
}

BucketPair &buckets_for_uid(VpnEngineContext *ctx, int32_t uid) {
    if (uid >= 0) {
        auto it = ctx->uid_buckets.find(uid);
        if (it != ctx->uid_buckets.end()) {
            return it->second;
        }
    }
    return ctx->global_buckets;
}

bool ip_addr_to_sockaddr(const ip_addr_t *addr, u16_t port_host, struct sockaddr_storage *ss, socklen_t *len) {
    std::memset(ss, 0, sizeof(*ss));
    if (IP_IS_V4(addr)) {
        auto *sin = reinterpret_cast<struct sockaddr_in *>(ss);
        sin->sin_family = AF_INET;
        sin->sin_port = htons(port_host);
        sin->sin_addr.s_addr = ip_2_ip4(addr)->addr;
        *len = sizeof(struct sockaddr_in);
        return true;
    }
    if (IP_IS_V6(addr)) {
        auto *sin6 = reinterpret_cast<struct sockaddr_in6 *>(ss);
        sin6->sin6_family = AF_INET6;
        sin6->sin6_port = htons(port_host);
        std::memcpy(&sin6->sin6_addr, ip_2_ip6(addr)->addr, 16);
        *len = sizeof(struct sockaddr_in6);
        return true;
    }
    return false;
}

bool sockaddr_to_ip_addr(const struct sockaddr_storage *ss, ip_addr_t *addr, u16_t *port_host) {
    if (ss->ss_family == AF_INET) {
        const auto *sin = reinterpret_cast<const struct sockaddr_in *>(ss);
        IP_SET_TYPE_VAL(*addr, IPADDR_TYPE_V4);
        ip_2_ip4(addr)->addr = sin->sin_addr.s_addr;
        *port_host = ntohs(sin->sin_port);
        return true;
    }
    if (ss->ss_family == AF_INET6) {
        const auto *sin6 = reinterpret_cast<const struct sockaddr_in6 *>(ss);
        const auto *bytes = reinterpret_cast<const uint8_t *>(&sin6->sin6_addr);
        // Check IPv4-mapped IPv6 ::ffff:a.b.c.d
        bool v4_mapped = true;
        for (int i = 0; i < 10; ++i) {
            if (bytes[i] != 0) { v4_mapped = false; break; }
        }
        if (v4_mapped && bytes[10] == 0xff && bytes[11] == 0xff) {
            IP_SET_TYPE_VAL(*addr, IPADDR_TYPE_V4);
            std::memcpy(&ip_2_ip4(addr)->addr, bytes + 12, 4);
        } else {
            IP_SET_TYPE_VAL(*addr, IPADDR_TYPE_V6);
            std::memcpy(ip_2_ip6(addr)->addr, &sin6->sin6_addr, 16);
            ip6_addr_clear_zone(ip_2_ip6(addr));
        }
        *port_host = ntohs(sin6->sin6_port);
        return true;
    }
    return false;
}

bool protect_upstream_fd(VpnEngineContext *ctx, JNIEnv *env, int fd) {
    if (!env || !ctx->callback_global || !ctx->protect_socket_mid) return false;
    jboolean ok = env->CallBooleanMethod(ctx->callback_global, ctx->protect_socket_mid, fd);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return false;
    }
    return ok == JNI_TRUE;
}

int32_t resolve_connection_uid(
    VpnEngineContext *ctx,
    JNIEnv *env,
    int proto,
    const ip_addr_t *src_ip,
    u16_t src_port,
    const ip_addr_t *dst_ip,
    u16_t dst_port
) {
    const bool need_uid = ctx->has_per_uid_rules ||
        ctx->track_session_uids.load(std::memory_order_relaxed) ||
        ctx->monitor_uid_traffic.load(std::memory_order_relaxed);
    if (!need_uid || !env || !ctx->callback_global || !ctx->resolve_uid_mid) {
        return -1;
    }

    int64_t now_ns = monotonic_ns();
    UidCacheKey cache_key{
        static_cast<int32_t>(proto),
        src_port,
        dst_port,
        hash_ip_addr(dst_ip),
    };
    auto cached = ctx->uid_cache.find(cache_key);
    if (cached != ctx->uid_cache.end() && now_ns < cached->second.expires_ns) {
        return cached->second.uid;
    }

    char src_buf[INET6_ADDRSTRLEN]{};
    char dst_buf[INET6_ADDRSTRLEN]{};
    if (IP_IS_V4(src_ip)) {
        inet_ntop(AF_INET, &ip_2_ip4(src_ip)->addr, src_buf, sizeof(src_buf));
    } else if (IP_IS_V6(src_ip)) {
        inet_ntop(AF_INET6, ip_2_ip6(src_ip)->addr, src_buf, sizeof(src_buf));
    }
    if (IP_IS_V4(dst_ip)) {
        inet_ntop(AF_INET, &ip_2_ip4(dst_ip)->addr, dst_buf, sizeof(dst_buf));
    } else if (IP_IS_V6(dst_ip)) {
        inet_ntop(AF_INET6, ip_2_ip6(dst_ip)->addr, dst_buf, sizeof(dst_buf));
    }

    jstring j_src = env->NewStringUTF(src_buf);
    jstring j_dst = env->NewStringUTF(dst_buf);
    jint uid = env->CallIntMethod(
        ctx->callback_global,
        ctx->resolve_uid_mid,
        static_cast<jint>(proto),
        j_src,
        static_cast<jint>(src_port),
        j_dst,
        static_cast<jint>(dst_port)
    );
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        uid = -1;
    }
    if (j_src) env->DeleteLocalRef(j_src);
    if (j_dst) env->DeleteLocalRef(j_dst);

    int32_t resolved = static_cast<int32_t>(uid);
    if (resolved >= 0) {
        if (ctx->uid_cache.size() >= MAX_UID_CACHE_ENTRIES) {
            ctx->uid_cache.clear();
        }
        ctx->uid_cache[cache_key] = UidCacheEntry{resolved, now_ns + UID_CACHE_TTL_NS};
    }
    return resolved;
}

void update_tun_epoll(VpnEngineContext *ctx) {
    bool want_out = !ctx->tun_tx_queue.empty();
    if (want_out == ctx->tun_tx_epoll_enabled) return;
    struct epoll_event ev {};
    ev.events = EPOLLIN | (want_out ? EPOLLOUT : 0);
    ev.data.ptr = &ctx->tun_tag;
    if (epoll_ctl(ctx->epoll_fd, EPOLL_CTL_MOD, ctx->tun_fd, &ev) == 0) {
        ctx->tun_tx_epoll_enabled = want_out;
    }
}

err_t enqueue_tun_packet(VpnEngineContext *ctx, struct pbuf *p) {
    if (!p || p->tot_len == 0) return ERR_OK;
    if (ctx->tun_tx_queue.empty()) {
        uint8_t stack_buf[2048];
        std::vector<uint8_t> heap_buf;
        uint8_t *dst = stack_buf;
        if (p->tot_len > sizeof(stack_buf)) {
            heap_buf.resize(p->tot_len);
            dst = heap_buf.data();
        }
        u16_t copied = pbuf_copy_partial(p, dst, p->tot_len, 0);
        if (copied == 0) return ERR_OK;
        ssize_t n = write(ctx->tun_fd, dst, copied);
        if (n == static_cast<ssize_t>(copied)) {
            return ERR_OK;
        }
        if (n < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
            if (ctx->tun_tx_queue.size() < MAX_TUN_TX_QUEUE_PACKETS) {
                std::vector<uint8_t> pkt(dst, dst + copied);
                ctx->tun_tx_queue.push_back(std::move(pkt));
                update_tun_epoll(ctx);
            }
            return ERR_OK;
        }
        return ERR_OK;
    }

    if (ctx->tun_tx_queue.size() >= MAX_TUN_TX_QUEUE_PACKETS) {
        return ERR_MEM;
    }
    std::vector<uint8_t> pkt(p->tot_len);
    u16_t copied = pbuf_copy_partial(p, pkt.data(), p->tot_len, 0);
    pkt.resize(copied);
    ctx->tun_tx_queue.push_back(std::move(pkt));
    update_tun_epoll(ctx);
    return ERR_OK;
}

err_t tun_netif_output_v4(struct netif *netif, struct pbuf *p, const ip4_addr_t *ipaddr) {
    auto *ctx = static_cast<VpnEngineContext *>(netif->state);
    return enqueue_tun_packet(ctx, p);
}

err_t tun_netif_output_v6(struct netif *netif, struct pbuf *p, const ip6_addr_t *ipaddr) {
    auto *ctx = static_cast<VpnEngineContext *>(netif->state);
    return enqueue_tun_packet(ctx, p);
}

err_t tun_netif_init(struct netif *netif) {
    auto *ctx = static_cast<VpnEngineContext *>(netif->state);
    netif->name[0] = 's';
    netif->name[1] = 'p';
    netif->output = tun_netif_output_v4;
    netif->output_ip6 = tun_netif_output_v6;
    netif->mtu = ctx->mtu;
#if LWIP_IPV6 && LWIP_ND6_ALLOW_RA_UPDATES
    netif->mtu6 = ctx->mtu;
#endif
    netif->flags = NETIF_FLAG_UP | NETIF_FLAG_LINK_UP |
                   NETIF_FLAG_PRETEND_TCP | NETIF_FLAG_PRETEND_UDP | NETIF_FLAG_PRETEND_ICMP;
    return ERR_OK;
}

size_t rx_min_wire_needed(const TcpSession *s, const TokenBucket &dl) {
    if (dl.rate_bps() == 0 || !s->pcb) return 1;
    u16_t snd_space = tcp_sndbuf(s->pcb);
    size_t max_possible = tcp_wire_bytes(snd_space, s->is_ipv6);
    size_t pacing = dl.min_pacing_bytes();
    return max_possible < pacing ? max_possible : pacing;
}

size_t tx_min_wire_needed(const TcpSession *s, const TokenBucket &ul) {
    if (ul.rate_bps() == 0 || s->tx_queue.empty()) return 1;
    size_t queued_wire = tcp_wire_bytes(s->tx_queue.size(), s->is_ipv6);
    size_t pacing = ul.min_pacing_bytes();
    return queued_wire < pacing ? queued_wire : pacing;
}

void update_tcp_epoll(TcpSession *s) {
    if (s->closed || s->sock_fd < 0) return;

    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    const bool need_dl_clock = (bp.dl.rate_bps() > 0);
    const bool need_ul_clock = (bp.ul.rate_bps() > 0);
    int64_t now_ns = (need_dl_clock || need_ul_clock) ? monotonic_ns() : 0;

    bool want_in = false;
    if (!s->connecting && !s->remote_eof_received && s->rx_queue.empty() && has_tcp_snd_space(s->pcb)) {
        if (!need_dl_clock) {
            want_in = true;
        } else {
            size_t min_wire = rx_min_wire_needed(s, bp.dl);
            if (bp.dl.nanos_until_available(now_ns, min_wire) == 0) {
                want_in = true;
            }
        }
    }

    bool want_out = false;
    if (s->connecting) {
        want_out = true;
    } else if (!s->tx_queue.empty()) {
        if (!need_ul_clock) {
            want_out = true;
        } else {
            size_t min_wire = tx_min_wire_needed(s, bp.ul);
            if (bp.ul.nanos_until_available(now_ns, min_wire) == 0) {
                want_out = true;
            }
        }
    }

    // Omit EPOLLRDHUP so a remote half-close never triggers an un-cleared 100% CPU busy-spin
    uint32_t desired = EPOLLERR | EPOLLHUP;
    if (want_in) desired |= EPOLLIN;
    if (want_out) desired |= EPOLLOUT;

    if (desired != s->current_events) {
        struct epoll_event ev {};
        ev.events = desired;
        ev.data.ptr = &s->tag;
        if (epoll_ctl(s->ctx->epoll_fd, EPOLL_CTL_MOD, s->sock_fd, &ev) == 0) {
            s->current_events = desired;
            s->rx_epoll_enabled = want_in;
            s->tx_epoll_enabled = want_out;
        }
    }
}

void close_tcp_session(TcpSession *s, bool abort_pcb) {
    if (!s || s->closed) return;
    s->closed = true;

    if (s->sock_fd >= 0) {
        epoll_ctl(s->ctx->epoll_fd, EPOLL_CTL_DEL, s->sock_fd, nullptr);
        close(s->sock_fd);
        s->sock_fd = -1;
    }

    if (s->pcb != nullptr) {
        struct tcp_pcb *pcb = s->pcb;
        s->pcb = nullptr;
        tcp_arg(pcb, nullptr);
        tcp_recv(pcb, nullptr);
        tcp_sent(pcb, nullptr);
        tcp_err(pcb, nullptr);
        tcp_poll(pcb, nullptr, 0);
        if (abort_pcb) {
            tcp_abort(pcb);
        } else {
            err_t err = tcp_close(pcb);
            if (err != ERR_OK) {
                tcp_abort(pcb);
            }
        }
    }

    if (s->ctx->tcp_sessions.erase(s) > 0) {
        s->ctx->active_tcp_count.store(static_cast<uint32_t>(s->ctx->tcp_sessions.size()), std::memory_order_relaxed);
        s->ctx->pending_tcp_delete.push_back(s);
    }
}

void drain_tcp_tx(TcpSession *s) {
    if (s->closed || s->sock_fd < 0 || s->connecting) return;

    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    constexpr size_t MAX_SEND_CHUNK = 16384;
    const uint64_t rate = bp.ul.rate_bps();
    const bool multi_flow = (rate > 0 && s->ctx->tcp_sessions.size() > 1);
    const size_t turn_limit = multi_flow ? std::max<size_t>(3000, static_cast<size_t>(rate / 20ULL)) : SIZE_MAX;
    size_t sent_this_turn = 0;

    while (!s->tx_queue.empty()) {
        if (sent_this_turn >= turn_limit) break;

        size_t chunk_payload = s->tx_queue.size() < MAX_SEND_CHUNK ? s->tx_queue.size() : MAX_SEND_CHUNK;
        size_t allowed_wire = 0;
        size_t payload_to_send = chunk_payload;

        if (rate > 0) {
            int64_t now_ns = monotonic_ns();
            size_t min_wire = tx_min_wire_needed(s, bp.ul);
            if (bp.ul.available_bytes(now_ns) < min_wire) break;

            size_t want_wire = tcp_wire_bytes(chunk_payload, s->is_ipv6);
            if (multi_flow && want_wire > (turn_limit - sent_this_turn)) {
                want_wire = turn_limit - sent_this_turn;
            }
            allowed_wire = bp.ul.try_consume(want_wire, now_ns);
            payload_to_send = tcp_payload_for_wire_budget(allowed_wire, s->is_ipv6);
            if (payload_to_send == 0) {
                bp.ul.refund(allowed_wire);
                break;
            }
            if (payload_to_send > chunk_payload) payload_to_send = chunk_payload;
        }

        ssize_t sent = send(s->sock_fd, s->tx_queue.data(), payload_to_send, MSG_NOSIGNAL);
        if (sent > 0) {
            size_t n = static_cast<size_t>(sent);
            size_t actual_wire = tcp_wire_bytes(n, s->is_ipv6);
            s->tx_queue.consume(n);
            uint64_t counted_tx = rate > 0 ? actual_wire : n;
            s->ctx->total_tx_bytes.fetch_add(counted_tx, std::memory_order_relaxed);
            record_uid_tx(s->ctx, s->uid, counted_tx);
            sent_this_turn += actual_wire;
            if (s->pcb != nullptr) {
                tcp_recved(s->pcb, static_cast<u16_t>(n));
            }
            if (rate > 0 && allowed_wire > actual_wire) {
                bp.ul.refund(allowed_wire - actual_wire);
            }
            if (n < payload_to_send) {
                break;
            }
        } else if (sent < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
            if (rate > 0) bp.ul.refund(allowed_wire);
            break;
        } else {
            if (rate > 0) bp.ul.refund(allowed_wire);
            close_tcp_session(s, true);
            return;
        }
    }

    if (s->local_fin_received && s->tx_queue.empty() && !s->shutdown_wr_sent && s->sock_fd >= 0) {
        shutdown(s->sock_fd, SHUT_WR);
        s->shutdown_wr_sent = true;
        if (s->remote_eof_received) {
            close_tcp_session(s, false);
            return;
        }
    }

    update_tcp_epoll(s);
}

bool flush_tcp_rx_queue(TcpSession *s) {
    bool wrote_any = false;
    while (!s->closed && s->pcb && !s->rx_queue.empty()) {
        if (tcp_sndqueuelen(s->pcb) >= (TCP_SND_QUEUELEN - 2)) break;
        u16_t snd_space = tcp_sndbuf(s->pcb);
        if (snd_space == 0) break;
        size_t chunk = std::min<size_t>(s->rx_queue.size(), snd_space);
        err_t err = tcp_write(s->pcb, s->rx_queue.data(), static_cast<u16_t>(chunk), TCP_WRITE_FLAG_COPY);
        if (err == ERR_OK) {
            s->rx_queue.consume(chunk);
            wrote_any = true;
        } else if (err == ERR_MEM) {
            break;
        } else {
            close_tcp_session(s, true);
            return false;
        }
    }
    if (wrote_any && !s->closed && s->pcb) {
        tcp_output(s->pcb);
    }
    if (!s->closed && s->rx_queue.empty() && s->remote_eof_received) {
        if (s->local_fin_received && s->tx_queue.empty()) {
            close_tcp_session(s, false);
        } else if (s->pcb && !s->shutdown_wr_sent) {
            tcp_shutdown(s->pcb, 0, 1);
        }
    }
    return wrote_any;
}

void drain_tcp_rx(TcpSession *s) {
    if (s->closed || s->sock_fd < 0 || s->connecting || !s->pcb) return;

    bool wrote_any = flush_tcp_rx_queue(s);
    if (s->closed || !s->pcb) return;
    if (!s->rx_queue.empty()) {
        update_tcp_epoll(s);
        return;
    }

    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    uint8_t buf[16384];
    const uint64_t rate = bp.dl.rate_bps();
    const bool multi_flow = (rate > 0 && s->ctx->tcp_sessions.size() > 1);
    const size_t turn_limit = multi_flow ? std::max<size_t>(3000, static_cast<size_t>(rate / 20ULL)) : SIZE_MAX;
    size_t rcvd_this_turn = 0;

    while (!s->closed && s->pcb && !s->remote_eof_received && s->rx_queue.empty()) {
        if (rcvd_this_turn >= turn_limit) break;

        if (!has_tcp_snd_space(s->pcb)) break;
        u16_t snd_space = tcp_sndbuf(s->pcb);

        size_t max_payload = sizeof(buf);
        if (snd_space < max_payload) max_payload = snd_space;
        size_t allowed_wire = 0;
        size_t read_limit = max_payload;

        if (rate > 0) {
            int64_t now_ns = monotonic_ns();
            size_t min_wire = rx_min_wire_needed(s, bp.dl);
            if (bp.dl.available_bytes(now_ns) < min_wire) break;

            size_t want_wire = tcp_wire_bytes(max_payload, s->is_ipv6);
            if (multi_flow && want_wire > (turn_limit - rcvd_this_turn)) {
                want_wire = turn_limit - rcvd_this_turn;
            }
            allowed_wire = bp.dl.try_consume(want_wire, now_ns);
            read_limit = tcp_payload_for_wire_budget(allowed_wire, s->is_ipv6);
            if (read_limit == 0) {
                bp.dl.refund(allowed_wire);
                break;
            }
            if (read_limit > max_payload) read_limit = max_payload;
        }

        ssize_t n = recv(s->sock_fd, buf, read_limit, 0);
        if (n > 0) {
            size_t bytes_read = static_cast<size_t>(n);
            size_t actual_wire = tcp_wire_bytes(bytes_read, s->is_ipv6);
            if (rate > 0 && allowed_wire > actual_wire) {
                bp.dl.refund(allowed_wire - actual_wire);
            }
            uint64_t counted_rx = rate > 0 ? actual_wire : static_cast<uint64_t>(bytes_read);
            u16_t len = static_cast<u16_t>(bytes_read);
            err_t err = tcp_write(s->pcb, buf, len, TCP_WRITE_FLAG_COPY);
            if (err == ERR_OK) {
                s->ctx->total_rx_bytes.fetch_add(counted_rx, std::memory_order_relaxed);
                record_uid_rx(s->ctx, s->uid, counted_rx);
                rcvd_this_turn += actual_wire;
                wrote_any = true;
            } else if (err == ERR_MEM) {
                // Transient lwIP pbuf/queue pressure: queue bytes instead of aborting healthy TCP stream
                s->rx_queue.append(buf, bytes_read);
                s->ctx->total_rx_bytes.fetch_add(counted_rx, std::memory_order_relaxed);
                record_uid_rx(s->ctx, s->uid, counted_rx);
                break;
            } else {
                close_tcp_session(s, true);
                return;
            }
        } else if (n == 0) {
            if (rate > 0) bp.dl.refund(allowed_wire);
            if (wrote_any && s->pcb) {
                tcp_output(s->pcb);
                wrote_any = false;
            }
            s->remote_eof_received = true;
            if (s->rx_queue.empty()) {
                if (s->local_fin_received && s->tx_queue.empty()) {
                    close_tcp_session(s, false);
                } else if (s->pcb) {
                    tcp_shutdown(s->pcb, 0, 1);
                }
            }
            return;
        } else {
            if (rate > 0) bp.dl.refund(allowed_wire);
            if (errno == EAGAIN || errno == EWOULDBLOCK) {
                break;
            }
            close_tcp_session(s, true);
            return;
        }
    }

    if (wrote_any && !s->closed && s->pcb) {
        tcp_output(s->pcb);
    }

    update_tcp_epoll(s);
}

err_t tcp_recv_cb(void *arg, struct tcp_pcb *pcb, struct pbuf *p, err_t err) {
    auto *s = static_cast<TcpSession *>(arg);
    if (!s || s->closed) {
        if (p) pbuf_free(p);
        return ERR_ABRT;
    }
    if (err != ERR_OK) {
        if (p) pbuf_free(p);
        close_tcp_session(s, true);
        return ERR_ABRT;
    }
    if (p == nullptr) {
        s->local_fin_received = true;
        drain_tcp_tx(s);
        return ERR_OK;
    }

    if (s->tx_queue.size() + p->tot_len > MAX_TCP_TX_QUEUE_BYTES) {
        // Tell lwIP to keep pbuf and retry later via poll, creating genuine TCP rwnd backpressure
        return ERR_MEM;
    }

    for (struct pbuf *q = p; q != nullptr; q = q->next) {
        const auto *bytes = static_cast<const uint8_t *>(q->payload);
        s->tx_queue.append(bytes, q->len);
    }
    pbuf_free(p);

    drain_tcp_tx(s);
    return ERR_OK;
}

err_t tcp_sent_cb(void *arg, struct tcp_pcb *pcb, u16_t len) {
    auto *s = static_cast<TcpSession *>(arg);
    if (!s || s->closed) return ERR_OK;
    if (!s->rx_queue.empty()) {
        flush_tcp_rx_queue(s);
    }
    if (!s->closed) {
        drain_tcp_rx(s);
    }
    return ERR_OK;
}

void tcp_err_cb(void *arg, err_t err) {
    auto *s = static_cast<TcpSession *>(arg);
    if (!s) return;
    // lwIP already freed pcb before invoking tcp_err
    s->pcb = nullptr;
    close_tcp_session(s, false);
}

err_t tcp_poll_cb(void *arg, struct tcp_pcb *pcb) {
    auto *s = static_cast<TcpSession *>(arg);
    if (!s || s->closed) return ERR_OK;
    drain_tcp_tx(s);
    if (!s->closed && !s->rx_queue.empty()) {
        flush_tcp_rx_queue(s);
    }
    if (!s->closed) drain_tcp_rx(s);
    return ERR_OK;
}

err_t tcp_accept_cb(void *arg, struct tcp_pcb *pcb, err_t err) {
    auto *ctx = static_cast<VpnEngineContext *>(arg);
    if (err != ERR_OK || !pcb || !ctx) {
        if (pcb) tcp_abort(pcb);
        return ERR_ABRT;
    }

    struct sockaddr_storage dst_ss {};
    socklen_t dst_len = 0;
    if (!ip_addr_to_sockaddr(&pcb->local_ip, pcb->local_port, &dst_ss, &dst_len)) {
        tcp_abort(pcb);
        return ERR_ABRT;
    }

    JNIEnv *env = nullptr;
    if (ctx->jvm) {
        ctx->jvm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    }

    int32_t uid = resolve_connection_uid(
        ctx, env, IPPROTO_TCP,
        &pcb->remote_ip, pcb->remote_port,
        &pcb->local_ip, pcb->local_port
    );
    if (is_uid_blocked(ctx, uid) && !is_dns_allowed_during_global_block(ctx, uid, pcb->local_port)) {
        tcp_abort(pcb);
        return ERR_ABRT;
    }

    int family = dst_ss.ss_family;
    int sock_fd = socket(family, SOCK_STREAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0);
    if (sock_fd < 0) {
        tcp_abort(pcb);
        return ERR_ABRT;
    }

    int one = 1;
    setsockopt(sock_fd, IPPROTO_TCP, TCP_NODELAY, &one, sizeof(one));
    // Clamp upstream socket receive buffer only when actively rate-limiting;
    // leave unlimited (0) sockets on kernel TCP auto-tuning for low CPU overhead.
    BucketPair &initial_bp = buckets_for_uid(ctx, uid);
    uint64_t dl_rate = initial_bp.dl.rate_bps();
    if (dl_rate > 0) {
        int rcvbuf = (dl_rate <= 250000ULL) ? 16384 : (dl_rate <= 1250000ULL ? 32768 : 65536);
        setsockopt(sock_fd, SOL_SOCKET, SO_RCVBUF, &rcvbuf, sizeof(rcvbuf));
    }

    if (env) {
        if (!protect_upstream_fd(ctx, env, sock_fd)) {
            close(sock_fd);
            tcp_abort(pcb);
            return ERR_ABRT;
        }
    }

    int rc = connect(sock_fd, reinterpret_cast<struct sockaddr *>(&dst_ss), dst_len);
    if (rc < 0 && errno != EINPROGRESS) {
        close(sock_fd);
        tcp_abort(pcb);
        return ERR_ABRT;
    }

    auto *s = new TcpSession();
    s->ctx = ctx;
    s->pcb = pcb;
    s->sock_fd = sock_fd;
    s->is_ipv6 = (family == AF_INET6);
    s->connecting = (rc < 0 && errno == EINPROGRESS);
    s->created_ns = monotonic_ns();
    s->uid = uid;

    struct epoll_event ev {};
    ev.events = EPOLLERR | EPOLLHUP | (s->connecting ? EPOLLOUT : EPOLLIN);
    ev.data.ptr = &s->tag;
    if (epoll_ctl(ctx->epoll_fd, EPOLL_CTL_ADD, sock_fd, &ev) < 0) {
        close(sock_fd);
        delete s;
        tcp_abort(pcb);
        return ERR_ABRT;
    }
    s->current_events = ev.events;
    s->rx_epoll_enabled = !s->connecting;
    s->tx_epoll_enabled = s->connecting;

    ctx->tcp_sessions.insert(s);
    ctx->active_tcp_count.store(static_cast<uint32_t>(ctx->tcp_sessions.size()), std::memory_order_relaxed);

    tcp_arg(pcb, s);
    tcp_recv(pcb, tcp_recv_cb);
    tcp_sent(pcb, tcp_sent_cb);
    tcp_err(pcb, tcp_err_cb);
    tcp_poll(pcb, tcp_poll_cb, 8);
    return ERR_OK;
}

void close_udp_session(UdpSession *s) {
    if (!s || s->closed) return;
    s->closed = true;

    if (s->sock_fd >= 0) {
        epoll_ctl(s->ctx->epoll_fd, EPOLL_CTL_DEL, s->sock_fd, nullptr);
        close(s->sock_fd);
        s->sock_fd = -1;
    }

    if (s->pcb != nullptr) {
        udp_recv(s->pcb, nullptr, nullptr);
        udp_remove(s->pcb);
        s->pcb = nullptr;
    }

    if (s->ctx->udp_sessions.erase(s) > 0) {
        s->ctx->active_udp_count.store(static_cast<uint32_t>(s->ctx->udp_sessions.size()), std::memory_order_relaxed);
        s->ctx->pending_udp_delete.push_back(s);
    }
}

void drain_udp_tx(UdpSession *s) {
    if (!s || s->closed || s->sock_fd < 0) return;
    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    const size_t udp_hdr = udp_header_bytes(s->is_ipv6);

    while (!s->tx_queue.empty()) {
        const UdpPacket &pkt = s->tx_queue.front();
        const size_t wire_cost = pkt.data.size() + udp_hdr;
        const bool throttle_ul = (pkt.port != 53 && bp.ul.rate_bps() > 0);
        const size_t token_cost = throttle_ul ? std::min(wire_cost, bp.ul.capacity_bytes()) : 0;
        // Fast-path DNS (port 53) without bandwidth throttling; clamp token cost to bucket capacity
        if (throttle_ul) {
            if (!bp.ul.try_consume_exact(token_cost, monotonic_ns())) {
                break;
            }
        }

        struct sockaddr_storage ss {};
        socklen_t len = 0;
        if (ip_addr_to_sockaddr(&pkt.addr, pkt.port, &ss, &len)) {
            ssize_t sent = sendto(s->sock_fd, pkt.data.data(), pkt.data.size(), 0,
                                  reinterpret_cast<struct sockaddr *>(&ss), len);
            if (sent > 0) {
                uint64_t counted = throttle_ul
                    ? static_cast<uint64_t>(wire_cost)
                    : static_cast<uint64_t>(sent);
                s->ctx->total_tx_bytes.fetch_add(counted, std::memory_order_relaxed);
                record_uid_tx(s->ctx, s->uid, counted);
            } else if (sent < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
                if (throttle_ul) {
                    bp.ul.refund(token_cost);
                }
                break;
            } else if (sent < 0 && errno == EINTR) {
                if (throttle_ul) {
                    bp.ul.refund(token_cost);
                }
                continue;
            } else if (sent < 0) {
                // Fatal routing/network error (ENETUNREACH, EHOSTUNREACH, ENETDOWN, EINVAL, etc.)
                if (throttle_ul) {
                    bp.ul.refund(token_cost);
                }
                close_udp_session(s);
                return;
            }
        }
        s->tx_queue.pop_front();
    }
}

void udp_session_recv_cb(
    void *arg,
    struct udp_pcb *pcb,
    struct pbuf *p,
    const ip_addr_t *addr,
    u16_t port
) {
    auto *s = static_cast<UdpSession *>(arg);
    if (!p) return;
    if (!s || s->closed) {
        pbuf_free(p);
        return;
    }

    u16_t dest_port = pcb->local_port;
    if (dest_port == 443 && should_block_quic(s->ctx, s->uid)) {
        send_icmp_port_unreachable(s->ctx, p);
        s->ctx->dropped_udp_packets.fetch_add(1, std::memory_order_relaxed);
        pbuf_free(p);
        return;
    }

    s->last_active_ns = monotonic_ns();

    if (s->tx_queue.size() >= MAX_UDP_RX_QUEUE_PACKETS) {
        s->ctx->dropped_udp_packets.fetch_add(1, std::memory_order_relaxed);
        pbuf_free(p);
        return;
    }

    UdpPacket pkt;
    pkt.data.resize(p->tot_len);
    u16_t copied = pbuf_copy_partial(p, pkt.data.data(), p->tot_len, 0);
    pkt.data.resize(copied);
    pkt.addr = pcb->local_ip;
    pkt.port = pcb->local_port;
    pbuf_free(p);

    s->tx_queue.push_back(std::move(pkt));
    drain_udp_tx(s);
}

static void udp_drop_recv_cb(
    void *arg,
    struct udp_pcb *pcb,
    struct pbuf *p,
    const ip_addr_t * /* addr */,
    u16_t /* port */
) {
    auto *ctx = static_cast<VpnEngineContext *>(arg);
    if (ctx) {
        ctx->dropped_udp_packets.fetch_add(1, std::memory_order_relaxed);
        if (p) {
            send_icmp_port_unreachable(ctx, p);
        }
    }
    if (p) {
        pbuf_free(p);
    }
    if (pcb) {
        udp_remove(pcb);
    }
}

void udp_accept_cb(
    void *arg,
    struct udp_pcb *pcb,
    struct pbuf *p,
    const ip_addr_t *addr,
    u16_t port
) {
    auto *ctx = static_cast<VpnEngineContext *>(arg);
    if (!ctx || !pcb) {
        if (p) pbuf_free(p);
        return;
    }

    JNIEnv *env = nullptr;
    if (ctx->jvm) {
        ctx->jvm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    }

    const ip_addr_t *dst_ip = (pcb->local_port != 0) ? &pcb->local_ip : addr;
    u16_t dst_port_resolved = (pcb->local_port != 0) ? pcb->local_port : port;
    int32_t uid = -1;
    if (dst_ip) {
        uid = resolve_connection_uid(
            ctx, env, IPPROTO_UDP,
            &pcb->remote_ip, pcb->remote_port,
            dst_ip, dst_port_resolved
        );
    }

    if (is_uid_blocked(ctx, uid) && !is_dns_allowed_during_global_block(ctx, uid, dst_port_resolved)) {
        udp_recv(pcb, udp_drop_recv_cb, ctx);
        return;
    }

    if (dst_port_resolved == 443 && should_block_quic(ctx, uid)) {
        udp_recv(pcb, udp_drop_recv_cb, ctx);
        return;
    }

    bool is_v6 = IP_IS_V6(&pcb->remote_ip);
    int family = is_v6 ? AF_INET6 : AF_INET;
    int sock_fd = socket(family, SOCK_DGRAM | SOCK_NONBLOCK | SOCK_CLOEXEC, 0);
    if (sock_fd < 0) {
        udp_recv(pcb, udp_drop_recv_cb, ctx);
        return;
    }
    if (is_v6) {
        int zero = 0;
        setsockopt(sock_fd, IPPROTO_IPV6, IPV6_V6ONLY, &zero, sizeof(zero));
    }

    if (env) {
        if (!protect_upstream_fd(ctx, env, sock_fd)) {
            close(sock_fd);
            udp_recv(pcb, udp_drop_recv_cb, ctx);
            return;
        }
    }

    auto *s = new UdpSession();
    s->ctx = ctx;
    s->pcb = pcb;
    s->sock_fd = sock_fd;
    s->is_ipv6 = is_v6;
    s->last_active_ns = monotonic_ns();
    s->uid = uid;

    struct epoll_event ev {};
    ev.events = EPOLLIN | EPOLLERR | EPOLLHUP;
    ev.data.ptr = &s->tag;
    if (epoll_ctl(ctx->epoll_fd, EPOLL_CTL_ADD, sock_fd, &ev) < 0) {
        close(sock_fd);
        delete s;
        udp_recv(pcb, udp_drop_recv_cb, ctx);
        return;
    }

    ctx->udp_sessions.insert(s);
    ctx->active_udp_count.store(static_cast<uint32_t>(ctx->udp_sessions.size()), std::memory_order_relaxed);
    udp_recv(pcb, udp_session_recv_cb, s);
}

void handle_udp_socket_readable(UdpSession *s) {
    if (!s || s->closed || s->sock_fd < 0 || !s->pcb) return;
    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    const size_t udp_hdr = udp_header_bytes(s->is_ipv6);
    uint8_t *buf = s->ctx->io_scratch_buf;
    constexpr size_t buf_size = sizeof(s->ctx->io_scratch_buf);

    for (int iter = 0; iter < 16; ++iter) {
        if (s->closed || !s->pcb) break;

        struct sockaddr_storage from_ss {};
        socklen_t from_len = sizeof(from_ss);
        ssize_t n = recvfrom(s->sock_fd, buf, buf_size, 0,
                             reinterpret_cast<struct sockaddr *>(&from_ss), &from_len);
        if (n < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK) break;
            close_udp_session(s);
            return;
        }
        if (n == 0) break;

        ip_addr_t from_ip {};
        u16_t from_port = 0;
        if (!sockaddr_to_ip_addr(&from_ss, &from_ip, &from_port)) continue;

        int64_t now_ns = monotonic_ns();
        s->last_active_ns = now_ns;
        const size_t wire_cost = static_cast<size_t>(n) + udp_hdr;

        // DNS bypasses download rate-limit; non-DNS UDP uses TokenBucket tail-drop (clamped to bucket capacity)
        if (from_port != 53 && bp.dl.rate_bps() > 0) {
            size_t token_cost = std::min(wire_cost, bp.dl.capacity_bytes());
            if (!bp.dl.try_consume_exact(token_cost, now_ns)) {
                s->ctx->dropped_udp_packets.fetch_add(1, std::memory_order_relaxed);
                continue;
            }
        }

        struct pbuf *q = pbuf_alloc(PBUF_TRANSPORT, static_cast<u16_t>(n), PBUF_RAM);
        if (!q) {
            s->ctx->dropped_udp_packets.fetch_add(1, std::memory_order_relaxed);
            continue;
        }
        std::memcpy(q->payload, buf, static_cast<size_t>(n));
        if (udp_sendfrom(s->pcb, q, &from_ip, from_port) == ERR_OK) {
            uint64_t counted = (from_port != 53 && bp.dl.rate_bps() > 0)
                ? static_cast<uint64_t>(wire_cost)
                : static_cast<uint64_t>(n);
            s->ctx->total_rx_bytes.fetch_add(counted, std::memory_order_relaxed);
            record_uid_rx(s->ctx, s->uid, counted);
        }
        pbuf_free(q);
    }
}

void backfill_session_uids(VpnEngineContext *ctx, JNIEnv *env) {
    if (!env || !ctx->monitor_uid_traffic.load(std::memory_order_acquire)) return;
    for (TcpSession *s : ctx->tcp_sessions) {
        if (!s->closed && s->uid < 0 && s->pcb) {
            s->uid = resolve_connection_uid(
                ctx, env, IPPROTO_TCP,
                &s->pcb->remote_ip, s->pcb->remote_port,
                &s->pcb->local_ip, s->pcb->local_port
            );
        }
    }
    for (UdpSession *s : ctx->udp_sessions) {
        if (!s->closed && s->uid < 0 && s->pcb && s->pcb->local_port != 0) {
            s->uid = resolve_connection_uid(
                ctx, env, IPPROTO_UDP,
                &s->pcb->remote_ip, s->pcb->remote_port,
                &s->pcb->local_ip, s->pcb->local_port
            );
        }
    }
}

void maybe_publish_uid_stats(
    VpnEngineContext *ctx,
    int64_t now_ns,
    bool force = false,
    bool ignore_monitor_flag = false
) {
    if (!force && !ctx->uid_traffic_dirty) return;
    if (!ignore_monitor_flag && !ctx->monitor_uid_traffic.load(std::memory_order_relaxed)) return;
    if (!force && (now_ns - ctx->last_uid_publish_ns < UID_STATS_PUBLISH_INTERVAL_NS)) return;
    if (ctx->uid_traffic.empty() && !ctx->uid_traffic_dirty) return;
    ctx->last_uid_publish_ns = now_ns;
    ctx->uid_traffic_dirty = false;

    std::lock_guard<std::mutex> lock(ctx->uid_stats_mutex);
    ctx->published_uid_stats.clear();
    ctx->published_uid_stats.reserve(ctx->uid_traffic.size());
    for (const auto &kv : ctx->uid_traffic) {
        ctx->published_uid_stats.push_back(UidTrafficEntry{
            kv.first,
            kv.second.first,
            kv.second.second,
        });
    }
}

void reset_all_connections(VpnEngineContext *ctx) {
    if (!ctx) return;
    LOGI("reset_all_connections: resetting %zu tcp and %zu udp sessions",
         ctx->tcp_sessions.size(), ctx->udp_sessions.size());
    std::vector<TcpSession *> active_tcp(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
    for (TcpSession *s : active_tcp) {
        if (!s->closed) {
            close_tcp_session(s, true);
        }
    }
    std::vector<UdpSession *> active_udp(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
    for (UdpSession *s : active_udp) {
        if (!s->closed) {
            close_udp_session(s);
        }
    }
    ctx->uid_cache.clear();
    flush_pending_deletes(ctx);
}

void apply_pending_config(VpnEngineContext *ctx, int64_t now_ns) {
    RuntimeConfig snapshot;
    {
        std::lock_guard<std::mutex> lock(ctx->config_mutex);
        if (ctx->desired_config.version == ctx->applied_config_version) return;
        snapshot = ctx->desired_config;
        ctx->applied_config_version = snapshot.version;
    }

    ctx->uid_cache.clear();
    ctx->global_blocked = (snapshot.global_dl_bps == BLOCKED_RATE_SENTINEL_BPS ||
                           snapshot.global_ul_bps == BLOCKED_RATE_SENTINEL_BPS);
    ctx->global_buckets.dl.update_rate(ctx->global_blocked ? 0ULL : snapshot.global_dl_bps, now_ns);
    ctx->global_buckets.ul.update_rate(ctx->global_blocked ? 0ULL : snapshot.global_ul_bps, now_ns);
    ctx->block_quic_udp443 = snapshot.block_quic_udp443;
    ctx->has_per_uid_rules = !snapshot.per_uid_limits.empty();

    LOGI("apply_pending_config: applied global_dl=%llu, global_ul=%llu, global_blocked=%d, quic=%d",
         (unsigned long long)snapshot.global_dl_bps,
         (unsigned long long)snapshot.global_ul_bps,
         ctx->global_blocked ? 1 : 0,
         snapshot.block_quic_udp443 ? 1 : 0);

    // Rebuild blocked UIDs and remove stale UID buckets
    ctx->blocked_uids.clear();
    for (auto it = ctx->uid_buckets.begin(); it != ctx->uid_buckets.end();) {
        auto found = snapshot.per_uid_limits.find(it->first);
        if (found == snapshot.per_uid_limits.end() ||
            found->second.first == BLOCKED_RATE_SENTINEL_BPS ||
            found->second.second == BLOCKED_RATE_SENTINEL_BPS) {
            it = ctx->uid_buckets.erase(it);
        } else {
            ++it;
        }
    }
    // Insert or update active UID limits / blocked UIDs
    for (const auto &[uid, rates] : snapshot.per_uid_limits) {
        if (rates.first == BLOCKED_RATE_SENTINEL_BPS || rates.second == BLOCKED_RATE_SENTINEL_BPS) {
            ctx->blocked_uids.insert(uid);
            continue;
        }
        auto it = ctx->uid_buckets.find(uid);
        if (it == ctx->uid_buckets.end()) {
            BucketPair bp{TokenBucket(rates.first), TokenBucket(rates.second)};
            ctx->uid_buckets.emplace(uid, std::move(bp));
        } else {
            it->second.dl.update_rate(rates.first, now_ns);
            it->second.ul.update_rate(rates.second, now_ns);
        }
    }

    // Immediately terminate active sessions belonging to newly blocked UIDs (or global cut)
    if (ctx->global_blocked || !ctx->blocked_uids.empty()) {
        std::vector<TcpSession *> active_tcp(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
        for (TcpSession *s : active_tcp) {
            if (!s->closed && is_uid_blocked(ctx, s->uid)) {
                close_tcp_session(s, true);
            }
        }
        std::vector<UdpSession *> active_udp(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
        for (UdpSession *s : active_udp) {
            if (!s->closed && is_uid_blocked(ctx, s->uid)) {
                close_udp_session(s);
            }
        }
    }

    for (TcpSession *s : ctx->tcp_sessions) {
        if (!s->closed) {
            update_tcp_epoll(s);
        }
    }
}

void handle_tun_readable(VpnEngineContext *ctx) {
    uint8_t *buf = ctx->io_scratch_buf;
    constexpr size_t buf_size = sizeof(ctx->io_scratch_buf);
    for (int i = 0; i < 64; ++i) {
        ssize_t n = read(ctx->tun_fd, buf, buf_size);
        if (n < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK) break;
            if (errno == EINTR) continue;
            LOGE("TUN read failed: errno=%d", errno);
            if (!ctx->stop_requested.load(std::memory_order_acquire)) {
                ctx->fatal_error = true;
                ctx->stop_requested.store(true, std::memory_order_release);
            }
            break;
        }
        if (n == 0) break;

        struct pbuf *p = pbuf_alloc(PBUF_RAW, static_cast<u16_t>(n), PBUF_POOL);
        if (!p) continue;
        if (pbuf_take(p, buf, static_cast<u16_t>(n)) != ERR_OK) {
            pbuf_free(p);
            continue;
        }
        if (ctx->tun_netif.input(p, &ctx->tun_netif) != ERR_OK) {
            pbuf_free(p);
        }
    }
}

void handle_tun_writable(VpnEngineContext *ctx) {
    while (!ctx->tun_tx_queue.empty()) {
        const auto &pkt = ctx->tun_tx_queue.front();
        ssize_t n = write(ctx->tun_fd, pkt.data(), pkt.size());
        if (n < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK) break;
        }
        ctx->tun_tx_queue.pop_front();
    }
    update_tun_epoll(ctx);
}

int compute_epoll_timeout_ms(VpnEngineContext *ctx, int64_t next_tcp_tmr_ns, int64_t next_slow_tmr_ns) {
    const bool has_tcp_work = !ctx->tcp_sessions.empty() || (tcp_active_pcbs != nullptr) || (tcp_tw_pcbs != nullptr);
    const bool has_udp_work = !ctx->udp_sessions.empty();

    // True Idle Sleep: zero active sessions and no TIME_WAIT PCBs -> block indefinitely until TUN packet or wake_fd.
    if (!has_tcp_work && !has_udp_work) {
        return -1;
    }

    int64_t now_ns = monotonic_ns();
    int64_t wait_ns = has_tcp_work
        ? (next_tcp_tmr_ns - now_ns)
        : (next_slow_tmr_ns - now_ns);
    if (wait_ns < 0) wait_ns = 0;

    for (TcpSession *s : ctx->tcp_sessions) {
        if (s->closed || s->connecting) continue;
        if (s->rx_epoll_enabled && (s->tx_epoll_enabled || s->tx_queue.empty())) continue;
        BucketPair &bp = buckets_for_uid(ctx, s->uid);
        if (!s->rx_epoll_enabled && !s->remote_eof_received && s->rx_queue.empty() && has_tcp_snd_space(s->pcb) && bp.dl.rate_bps() > 0) {
            size_t min_wire = rx_min_wire_needed(s, bp.dl);
            int64_t dl_wait = bp.dl.nanos_until_available(now_ns, min_wire);
            if (dl_wait < wait_ns) wait_ns = dl_wait;
        }
        if (!s->tx_epoll_enabled && !s->tx_queue.empty() && bp.ul.rate_bps() > 0) {
            size_t min_wire = tx_min_wire_needed(s, bp.ul);
            int64_t ul_wait = bp.ul.nanos_until_available(now_ns, min_wire);
            if (ul_wait < wait_ns) wait_ns = ul_wait;
        }
    }

    for (UdpSession *s : ctx->udp_sessions) {
        if (s->closed || s->tx_queue.empty()) continue;
        BucketPair &bp = buckets_for_uid(ctx, s->uid);
        if (bp.ul.rate_bps() > 0 && s->tx_queue.front().port != 53) {
            size_t raw_wire = s->tx_queue.front().data.size() + udp_header_bytes(s->is_ipv6);
            size_t min_wire = std::min(raw_wire, bp.ul.capacity_bytes());
            int64_t ul_wait = bp.ul.nanos_until_available(now_ns, min_wire);
            if (ul_wait < wait_ns) wait_ns = ul_wait;
        }
    }

    int64_t max_ms = has_tcp_work ? 250LL : 1000LL;
    int64_t ms = (wait_ns + 999999LL) / 1000000LL;
    if (ms < 1 && wait_ns > 0) ms = 1;
    if (ms > max_ms) ms = max_ms;
    return static_cast<int>(ms);
}

void flush_pending_deletes(VpnEngineContext *ctx) {
    for (TcpSession *s : ctx->pending_tcp_delete) {
        delete s;
    }
    ctx->pending_tcp_delete.clear();

    for (UdpSession *s : ctx->pending_udp_delete) {
        delete s;
    }
    ctx->pending_udp_delete.clear();
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeCreate(
    JNIEnv *env,
    jobject /* thiz */,
    jobject callback
) {
    auto *ctx = new VpnEngineContext();
    env->GetJavaVM(&ctx->jvm);
    if (callback) {
        ctx->callback_global = env->NewGlobalRef(callback);
        jclass cls = env->GetObjectClass(callback);
        ctx->protect_socket_mid = env->GetMethodID(cls, "protectSocket", "(I)Z");
        ctx->resolve_uid_mid = env->GetMethodID(
            cls,
            "resolveConnectionUid",
            "(ILjava/lang/String;ILjava/lang/String;I)I"
        );
        env->DeleteLocalRef(cls);
    }
    ctx->wake_fd = eventfd(0, EFD_NONBLOCK | EFD_CLOEXEC);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeUpdateLimits(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jlong globalDlBps,
    jlong globalUlBps,
    jboolean blockQuicUdp443,
    jintArray perAppUids,
    jlongArray perAppDlBps,
    jlongArray perAppUlBps
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx) return;

    LOGI("nativeUpdateLimits called: global_dl=%lld, global_ul=%lld, blockQuic=%d",
         (long long)globalDlBps, (long long)globalUlBps, blockQuicUdp443 ? 1 : 0);

    std::unordered_map<int32_t, std::pair<uint64_t, uint64_t>> uid_map;
    if (perAppUids && perAppDlBps && perAppUlBps) {
        jsize count = env->GetArrayLength(perAppUids);
        if (count > 0 &&
            env->GetArrayLength(perAppDlBps) == count &&
            env->GetArrayLength(perAppUlBps) == count) {
            jint *uids = env->GetIntArrayElements(perAppUids, nullptr);
            jlong *dls = env->GetLongArrayElements(perAppDlBps, nullptr);
            jlong *uls = env->GetLongArrayElements(perAppUlBps, nullptr);
            for (jsize i = 0; i < count; ++i) {
                uint64_t dl = dls[i] > 0 ? static_cast<uint64_t>(dls[i]) : 0ULL;
                uint64_t ul = uls[i] > 0 ? static_cast<uint64_t>(uls[i]) : 0ULL;
                uid_map[static_cast<int32_t>(uids[i])] = {dl, ul};
            }
            env->ReleaseIntArrayElements(perAppUids, uids, JNI_ABORT);
            env->ReleaseLongArrayElements(perAppDlBps, dls, JNI_ABORT);
            env->ReleaseLongArrayElements(perAppUlBps, uls, JNI_ABORT);
        }
    }

    {
        std::lock_guard<std::mutex> lock(ctx->config_mutex);
        ctx->desired_config.global_dl_bps = globalDlBps > 0 ? static_cast<uint64_t>(globalDlBps) : 0ULL;
        ctx->desired_config.global_ul_bps = globalUlBps > 0 ? static_cast<uint64_t>(globalUlBps) : 0ULL;
        ctx->desired_config.block_quic_udp443 = (blockQuicUdp443 == JNI_TRUE);
        ctx->desired_config.per_uid_limits = std::move(uid_map);
        ctx->desired_config.version += 1;
    }

    if (ctx->wake_fd >= 0) {
        uint64_t one = 1;
        write(ctx->wake_fd, &one, sizeof(one));
    }
}

JNIEXPORT jint JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeRun(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jint tunFd,
    jint mtu
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx || tunFd < 0) return -1;

    ctx->tun_fd = tunFd;
    ctx->mtu = static_cast<uint16_t>(mtu > 576 ? mtu : 1500);

    int flags = fcntl(ctx->tun_fd, F_GETFL, 0);
    if (flags < 0 || fcntl(ctx->tun_fd, F_SETFL, flags | O_NONBLOCK) < 0) {
        LOGE("Failed to set TUN non-blocking");
        return -2;
    }

    ctx->epoll_fd = epoll_create1(EPOLL_CLOEXEC);
    if (ctx->epoll_fd < 0) {
        LOGE("Failed to create epoll_fd");
        return -3;
    }

    lwip_init();

    ip4_addr_t ip4, mask4, gw4;
    IP4_ADDR(&ip4, 10, 254, 254, 2);
    IP4_ADDR(&mask4, 255, 255, 255, 255);
    IP4_ADDR(&gw4, 10, 254, 254, 1);

    netif_add(&ctx->tun_netif, &ip4, &mask4, &gw4, ctx, tun_netif_init, ip_input);
#if LWIP_IPV6
    netif_create_ip6_linklocal_address(&ctx->tun_netif, 1);
    ip6_addr_t ip6;
    ip6addr_aton("fd00:1:fd00::2", &ip6);
    s8_t ip6_idx = 0;
    netif_add_ip6_address(&ctx->tun_netif, &ip6, &ip6_idx);
    if (ip6_idx >= 0) {
        netif_ip6_addr_set_state(&ctx->tun_netif, ip6_idx, IP6_ADDR_VALID);
    }
#endif
    netif_set_up(&ctx->tun_netif);
    netif_set_link_up(&ctx->tun_netif);
    netif_set_default(&ctx->tun_netif);

    ctx->tcp_listener = tcp_new_ip_type(IPADDR_TYPE_ANY);
    if (ctx->tcp_listener) {
        tcp_bind_netif(ctx->tcp_listener, &ctx->tun_netif);
        tcp_bind(ctx->tcp_listener, nullptr, 0);
        ctx->tcp_listener = tcp_listen(ctx->tcp_listener);
        if (ctx->tcp_listener) {
            tcp_arg(ctx->tcp_listener, ctx);
            tcp_accept(ctx->tcp_listener, tcp_accept_cb);
        }
    }

    ctx->udp_listener = udp_new_ip_type(IPADDR_TYPE_ANY);
    if (ctx->udp_listener) {
        udp_bind_netif(ctx->udp_listener, &ctx->tun_netif);
        udp_bind(ctx->udp_listener, nullptr, 0);
        udp_recv(ctx->udp_listener, udp_accept_cb, ctx);
    }

    struct epoll_event tun_ev {};
    tun_ev.events = EPOLLIN;
    tun_ev.data.ptr = &ctx->tun_tag;
    epoll_ctl(ctx->epoll_fd, EPOLL_CTL_ADD, ctx->tun_fd, &tun_ev);

    struct epoll_event wake_ev {};
    wake_ev.events = EPOLLIN;
    wake_ev.data.ptr = &ctx->wake_tag;
    epoll_ctl(ctx->epoll_fd, EPOLL_CTL_ADD, ctx->wake_fd, &wake_ev);

    int64_t now_ns = monotonic_ns();
    apply_pending_config(ctx, now_ns);
    int64_t next_tcp_tmr_ns = now_ns + TCP_TIMER_INTERVAL_NS;
    int64_t next_slow_tmr_ns = now_ns + SLOW_TIMER_INTERVAL_NS;

    LOGI("Native VPN engine loop started (mtu=%u)", ctx->mtu);

    struct epoll_event events[MAX_EPOLL_EVENTS];
    while (!ctx->stop_requested.load(std::memory_order_acquire)) {
        int timeout_ms = compute_epoll_timeout_ms(ctx, next_tcp_tmr_ns, next_slow_tmr_ns);
        if (timeout_ms < 0 && ctx->uid_traffic_dirty) {
            maybe_publish_uid_stats(ctx, monotonic_ns(), true);
        }
        int nfds = epoll_wait(ctx->epoll_fd, events, MAX_EPOLL_EVENTS, timeout_ms);
        if (nfds < 0) {
            if (errno == EINTR) continue;
            LOGE("epoll_wait failed: errno=%d", errno);
            ctx->fatal_error = true;
            break;
        }
        if (timeout_ms < 0) {
            // Woke from deep idle sleep -> reset timers to avoid firing stale backlogs
            int64_t wake_ns = monotonic_ns();
            next_tcp_tmr_ns = wake_ns + TCP_TIMER_INTERVAL_NS;
            next_slow_tmr_ns = wake_ns + SLOW_TIMER_INTERVAL_NS;
        }

        for (int i = 0; i < nfds; ++i) {
            auto *tag = static_cast<EpollTag *>(events[i].data.ptr);
            uint32_t ev = events[i].events;
            if (!tag) continue;

            switch (tag->kind) {
                case EpollTag::Kind::WAKE: {
                    uint64_t val = 0;
                    while (read(ctx->wake_fd, &val, sizeof(val)) > 0) {}
                    int64_t wake_now_ns = monotonic_ns();
                    apply_pending_config(ctx, wake_now_ns);
                    if (ctx->reset_connections_pending.exchange(false, std::memory_order_acq_rel)) {
                        reset_all_connections(ctx);
                    }
                    if (ctx->uid_backfill_pending.exchange(false, std::memory_order_acq_rel)) {
                        backfill_session_uids(ctx, env);
                        maybe_publish_uid_stats(ctx, wake_now_ns, true);
                    }
                    break;
                }
                case EpollTag::Kind::TUN: {
                    if (ev & EPOLLIN) handle_tun_readable(ctx);
                    if (ev & EPOLLOUT) handle_tun_writable(ctx);
                    break;
                }
                case EpollTag::Kind::TCP: {
                    auto *s = static_cast<TcpSession *>(tag->ptr);
                    if (!s || s->closed) break;
                    if (s->connecting) {
                        int err = 0;
                        socklen_t err_len = sizeof(err);
                        if (getsockopt(s->sock_fd, SOL_SOCKET, SO_ERROR, &err, &err_len) < 0 || err != 0) {
                            close_tcp_session(s, true);
                            break;
                        }
                        s->connecting = false;
                        update_tcp_epoll(s);
                    }
                    if (!s->closed && (ev & EPOLLIN)) {
                        drain_tcp_rx(s);
                    }
                    if (!s->closed && (ev & EPOLLOUT)) {
                        drain_tcp_tx(s);
                    }
                    if (!s->closed && (ev & EPOLLERR)) {
                        close_tcp_session(s, true);
                    } else if (!s->closed && (ev & EPOLLHUP)) {
                        int pending = 0;
                        ioctl(s->sock_fd, FIONREAD, &pending);
                        if (!s->remote_eof_received) {
                            // Drain remaining readable bytes / EOF gracefully instead of RSTing healthy data
                            drain_tcp_rx(s);
                        } else if (pending <= 0 && s->rx_queue.empty() && s->tx_queue.empty()) {
                            close_tcp_session(s, false);
                        }
                    }
                    break;
                }
                case EpollTag::Kind::UDP: {
                    auto *s = static_cast<UdpSession *>(tag->ptr);
                    if (!s || s->closed) break;
                    if (ev & EPOLLIN) {
                        handle_udp_socket_readable(s);
                    }
                    if (!s->closed && (ev & (EPOLLERR | EPOLLHUP))) {
                        close_udp_session(s);
                    }
                    break;
                }
            }
        }

        // Re-wake only throttled TCP sessions in round-robin order using reusable scratch storage (zero heap alloc)
        ctx->scratch_tcp.clear();
        for (TcpSession *s : ctx->tcp_sessions) {
            if (s->closed || s->connecting) continue;
            bool need_rx = !s->rx_epoll_enabled && !s->remote_eof_received && s->rx_queue.empty() && has_tcp_snd_space(s->pcb);
            bool need_tx = !s->tx_epoll_enabled && !s->tx_queue.empty();
            if (need_rx || need_tx) {
                ctx->scratch_tcp.push_back(s);
            }
        }
        if (!ctx->scratch_tcp.empty()) {
            size_t count = ctx->scratch_tcp.size();
            size_t start_idx = ctx->tcp_rr_cursor % count;
            ctx->tcp_rr_cursor = (start_idx + 1) % count;
            int64_t rr_now_ns = monotonic_ns();
            for (size_t offset = 0; offset < count; ++offset) {
                TcpSession *s = ctx->scratch_tcp[(start_idx + offset) % count];
                if (s->closed || s->connecting) continue;
                BucketPair &bp = buckets_for_uid(ctx, s->uid);
                if (!s->rx_epoll_enabled && !s->remote_eof_received && s->rx_queue.empty() && has_tcp_snd_space(s->pcb)) {
                    size_t min_wire = rx_min_wire_needed(s, bp.dl);
                    if (bp.dl.rate_bps() == 0 || bp.dl.nanos_until_available(rr_now_ns, min_wire) == 0) {
                        drain_tcp_rx(s);
                    }
                }
                if (!s->closed && !s->tx_epoll_enabled && !s->tx_queue.empty()) {
                    size_t min_wire = tx_min_wire_needed(s, bp.ul);
                    if (bp.ul.rate_bps() == 0 || bp.ul.nanos_until_available(rr_now_ns, min_wire) == 0) {
                        drain_tcp_tx(s);
                    }
                }
            }
        }

        // Re-drain only UDP sessions that actually have queued datagrams (zero heap alloc)
        ctx->scratch_udp.clear();
        for (UdpSession *s : ctx->udp_sessions) {
            if (!s->closed && !s->tx_queue.empty()) {
                ctx->scratch_udp.push_back(s);
            }
        }
        for (UdpSession *s : ctx->scratch_udp) {
            if (!s->closed && !s->tx_queue.empty()) {
                drain_udp_tx(s);
            }
        }

        if (ctx->reset_connections_pending.exchange(false, std::memory_order_acq_rel)) {
            reset_all_connections(ctx);
        }
        if (ctx->uid_backfill_pending.exchange(false, std::memory_order_acq_rel)) {
            backfill_session_uids(ctx, env);
        }
        if (ctx->uid_traffic_dirty) {
            maybe_publish_uid_stats(ctx, monotonic_ns());
        }

        const bool has_tcp_timers = !ctx->tcp_sessions.empty() || (tcp_active_pcbs != nullptr) || (tcp_tw_pcbs != nullptr);
        const bool has_slow_timers = has_tcp_timers || !ctx->udp_sessions.empty();
        if (has_slow_timers) {
            now_ns = monotonic_ns();
            if (has_tcp_timers && now_ns >= next_tcp_tmr_ns) {
                tcp_tmr();
                next_tcp_tmr_ns = now_ns + TCP_TIMER_INTERVAL_NS;
            }

            if (now_ns >= next_slow_tmr_ns) {
                ip_reass_tmr();
                ip6_reass_tmr();
                nd6_tmr();
                if (!ctx->tcp_sessions.empty()) {
                    ctx->scratch_tcp.assign(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
                    for (TcpSession *s : ctx->scratch_tcp) {
                        if (!s->closed && s->connecting && (now_ns - s->created_ns) > 10LL * 1000LL * 1000LL * 1000LL) {
                            close_tcp_session(s, true);
                        }
                    }
                }
                if (!ctx->udp_sessions.empty()) {
                    ctx->scratch_udp.assign(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
                    for (UdpSession *s : ctx->scratch_udp) {
                        if (!s->closed && (now_ns - s->last_active_ns) > UDP_IDLE_TIMEOUT_NS) {
                            close_udp_session(s);
                        }
                    }
                }
                next_slow_tmr_ns = now_ns + SLOW_TIMER_INTERVAL_NS;
            }
        }

        flush_pending_deletes(ctx);
    }

    // Cleanup remaining sessions
    std::vector<TcpSession *> rem_tcp(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
    for (TcpSession *s : rem_tcp) close_tcp_session(s, true);
    std::vector<UdpSession *> rem_udp(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
    for (UdpSession *s : rem_udp) close_udp_session(s);
    flush_pending_deletes(ctx);
    if (!ctx->uid_traffic.empty()) {
        maybe_publish_uid_stats(ctx, monotonic_ns(), true, true);
    }

    if (ctx->tcp_listener) {
        tcp_close(ctx->tcp_listener);
        ctx->tcp_listener = nullptr;
    }
    if (ctx->udp_listener) {
        udp_remove(ctx->udp_listener);
        ctx->udp_listener = nullptr;
    }
    netif_remove(&ctx->tun_netif);
    lwip_fini();

    if (ctx->epoll_fd >= 0) {
        close(ctx->epoll_fd);
        ctx->epoll_fd = -1;
    }

    LOGI("Native VPN engine loop stopped (fatal_error=%d)", ctx->fatal_error ? 1 : 0);
    return ctx->fatal_error ? -4 : 0;
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeResetConnections(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong handle
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx) return;
    ctx->reset_connections_pending.store(true, std::memory_order_release);
    if (ctx->wake_fd >= 0) {
        uint64_t one = 1;
        write(ctx->wake_fd, &one, sizeof(one));
    }
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeStop(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong handle
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx) return;
    ctx->stop_requested.store(true, std::memory_order_release);
    if (ctx->wake_fd >= 0) {
        uint64_t one = 1;
        write(ctx->wake_fd, &one, sizeof(one));
    }
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeGetStats(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jlongArray outStats
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx || !outStats || env->GetArrayLength(outStats) < 5) return;
    jlong stats[5];
    stats[0] = static_cast<jlong>(ctx->total_rx_bytes.load(std::memory_order_relaxed));
    stats[1] = static_cast<jlong>(ctx->total_tx_bytes.load(std::memory_order_relaxed));
    stats[2] = static_cast<jlong>(ctx->active_tcp_count.load(std::memory_order_relaxed));
    stats[3] = static_cast<jlong>(ctx->active_udp_count.load(std::memory_order_relaxed));
    stats[4] = static_cast<jlong>(ctx->dropped_udp_packets.load(std::memory_order_relaxed));
    env->SetLongArrayRegion(outStats, 0, 5, stats);
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeSetSessionUidTrackingEnabled(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong handle,
    jboolean enabled
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx) return;
    ctx->track_session_uids.store(enabled == JNI_TRUE, std::memory_order_release);
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeSetUidMonitoringEnabled(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong handle,
    jboolean enabled
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx) return;
    bool enable = (enabled == JNI_TRUE);
    bool prev = ctx->monitor_uid_traffic.exchange(enable, std::memory_order_acq_rel);
    if (enable && !prev) {
        ctx->uid_backfill_pending.store(true, std::memory_order_release);
        if (ctx->wake_fd >= 0) {
            uint64_t one = 1;
            write(ctx->wake_fd, &one, sizeof(one));
        }
    }
}

JNIEXPORT jint JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeGetUidTrafficStats(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle,
    jlongArray outTriples
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx || !outTriples) return 0;
    jsize len = env->GetArrayLength(outTriples);
    jsize maxEntries = len / 3;
    if (maxEntries <= 0) return 0;

    constexpr jsize STACK_CAP = 64;
    jlong localBuf[STACK_CAP * 3];
    jsize limit = std::min(maxEntries, STACK_CAP);
    jsize count = 0;
    {
        std::lock_guard<std::mutex> lock(ctx->uid_stats_mutex);
        for (const auto &entry : ctx->published_uid_stats) {
            if (count >= limit) break;
            localBuf[count * 3] = static_cast<jlong>(entry.uid);
            localBuf[count * 3 + 1] = static_cast<jlong>(entry.rx_bytes);
            localBuf[count * 3 + 2] = static_cast<jlong>(entry.tx_bytes);
            ++count;
        }
    }
    if (count > 0) {
        env->SetLongArrayRegion(outTriples, 0, count * 3, localBuf);
    }
    return count;
}

JNIEXPORT void JNICALL
Java_com_shehabgo_speedinternet_core_network_NativeVpnEngine_nativeDestroy(
    JNIEnv *env,
    jobject /* thiz */,
    jlong handle
) {
    auto *ctx = reinterpret_cast<VpnEngineContext *>(handle);
    if (!ctx) return;
    if (ctx->wake_fd >= 0) {
        close(ctx->wake_fd);
        ctx->wake_fd = -1;
    }
    if (ctx->callback_global) {
        env->DeleteGlobalRef(ctx->callback_global);
        ctx->callback_global = nullptr;
    }
    delete ctx;
}

} // extern "C"
