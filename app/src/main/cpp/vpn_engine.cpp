#include <jni.h>
#include <android/log.h>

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
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>
#include <unordered_map>
#include <unordered_set>
#include <vector>

extern "C" {
#include "lwip/init.h"
#include "lwip/ip.h"
#include "lwip/ip4_frag.h"
#include "lwip/ip6.h"
#include "lwip/ip6_frag.h"
#include "lwip/nd6.h"
#include "lwip/netif.h"
#include "lwip/pbuf.h"
#include "lwip/priv/tcp_priv.h"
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
    explicit TokenBucket(uint64_t rate_bps = 0, int64_t burst_ms = 100)
        : rate_bps_(rate_bps), burst_ms_(burst_ms) {
        capacity_ = compute_capacity(rate_bps_);
        tokens_ = capacity_;
        last_refill_ns_ = monotonic_ns();
    }

    void update_rate(uint64_t new_rate_bps, int64_t now_ns) {
        refill(now_ns);
        uint64_t old_rate = rate_bps_;
        rate_bps_ = new_rate_bps;
        capacity_ = compute_capacity(rate_bps_);
        if (rate_bps_ == 0 || old_rate == 0) {
            tokens_ = capacity_;
        } else if (tokens_ > capacity_) {
            tokens_ = capacity_;
        }
    }

    uint64_t rate_bps() const { return rate_bps_; }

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
    double compute_capacity(uint64_t rate_bps) const {
        if (rate_bps == 0) return 1e15;
        double burst = (static_cast<double>(rate_bps) * static_cast<double>(burst_ms_)) / 1000.0;
        return burst < 4096.0 ? 4096.0 : burst;
    }

    void refill(int64_t now_ns) {
        int64_t elapsed = now_ns - last_refill_ns_;
        last_refill_ns_ = now_ns;
        if (rate_bps_ == 0 || elapsed <= 0) return;
        double added = (static_cast<double>(elapsed) / 1e9) * static_cast<double>(rate_bps_);
        tokens_ += added;
        if (tokens_ > capacity_) tokens_ = capacity_;
    }

    uint64_t rate_bps_ = 0;
    int64_t burst_ms_ = 100;
    double capacity_ = 1e15;
    double tokens_ = 1e15;
    int64_t last_refill_ns_ = 0;
};

struct BucketPair {
    TokenBucket dl;
    TokenBucket ul;
};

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
    bool connecting = false;
    bool local_fin_received = false;
    bool remote_eof_received = false;
    bool shutdown_wr_sent = false;
    bool closed = false;
    bool rx_epoll_enabled = false;
    bool tx_epoll_enabled = false;
    uint32_t current_events = 0;
    std::deque<uint8_t> tx_queue;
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

    std::atomic<uint64_t> total_rx_bytes{0};
    std::atomic<uint64_t> total_tx_bytes{0};
    std::atomic<uint32_t> active_tcp_count{0};
    std::atomic<uint32_t> active_udp_count{0};
    std::atomic<uint64_t> dropped_udp_packets{0};
};

// Forward declarations
void close_tcp_session(TcpSession *s, bool abort_pcb);
void close_udp_session(UdpSession *s);
void update_tcp_epoll(TcpSession *s);
void drain_tcp_tx(TcpSession *s, int64_t now_ns);
void drain_tcp_rx(TcpSession *s, int64_t now_ns);

constexpr uint64_t BLOCKED_RATE_SENTINEL_BPS = 1ULL;

bool is_uid_blocked(VpnEngineContext *ctx, int32_t uid) {
    return uid >= 0 && ctx->blocked_uids.find(uid) != ctx->blocked_uids.end();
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
    if (!ctx->has_per_uid_rules || !env || !ctx->callback_global || !ctx->resolve_uid_mid) {
        return -1;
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
    return static_cast<int32_t>(uid);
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

void update_tcp_epoll(TcpSession *s) {
    if (s->closed || s->sock_fd < 0) return;

    int64_t now_ns = monotonic_ns();
    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);

    bool want_in = false;
    if (!s->connecting && !s->remote_eof_received && s->pcb != nullptr) {
        u16_t snd_space = tcp_sndbuf(s->pcb);
        if (snd_space > 0 && (bp.dl.rate_bps() == 0 || bp.dl.nanos_until_available(now_ns, 1) == 0)) {
            want_in = true;
        }
    }

    bool want_out = false;
    if (s->connecting) {
        want_out = true;
    } else if (!s->tx_queue.empty()) {
        if (bp.ul.rate_bps() == 0 || bp.ul.nanos_until_available(now_ns, 1) == 0) {
            want_out = true;
        }
    }

    uint32_t desired = EPOLLERR | EPOLLHUP | EPOLLRDHUP;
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

void drain_tcp_tx(TcpSession *s, int64_t now_ns) {
    if (s->closed || s->sock_fd < 0 || s->connecting) return;

    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    uint8_t buf[16384];

    while (!s->tx_queue.empty()) {
        size_t chunk = s->tx_queue.size() < sizeof(buf) ? s->tx_queue.size() : sizeof(buf);
        size_t allowed = bp.ul.try_consume(chunk, now_ns);
        if (allowed == 0) break;

        for (size_t i = 0; i < allowed; ++i) {
            buf[i] = s->tx_queue[i];
        }

        ssize_t sent = send(s->sock_fd, buf, allowed, MSG_NOSIGNAL);
        if (sent > 0) {
            size_t n = static_cast<size_t>(sent);
            s->tx_queue.erase(s->tx_queue.begin(), s->tx_queue.begin() + n);
            s->ctx->total_tx_bytes.fetch_add(n, std::memory_order_relaxed);
            if (s->pcb != nullptr) {
                tcp_recved(s->pcb, static_cast<u16_t>(n));
            }
            if (n < allowed) {
                bp.ul.refund(allowed - n);
                break;
            }
        } else if (sent < 0 && (errno == EAGAIN || errno == EWOULDBLOCK)) {
            bp.ul.refund(allowed);
            break;
        } else {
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

void drain_tcp_rx(TcpSession *s, int64_t now_ns) {
    if (s->closed || s->sock_fd < 0 || s->connecting || !s->pcb) return;

    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    uint8_t buf[16384];

    while (!s->closed && s->pcb && !s->remote_eof_received) {
        u16_t snd_space = tcp_sndbuf(s->pcb);
        if (snd_space == 0) break;

        size_t max_read = sizeof(buf);
        if (snd_space < max_read) max_read = snd_space;
        size_t allowed = bp.dl.try_consume(max_read, now_ns);
        if (allowed == 0) break;

        ssize_t n = recv(s->sock_fd, buf, allowed, 0);
        if (n > 0) {
            size_t bytes_read = static_cast<size_t>(n);
            if (bytes_read < allowed) {
                bp.dl.refund(allowed - bytes_read);
            }
            u16_t len = static_cast<u16_t>(bytes_read);
            err_t err = tcp_write(s->pcb, buf, len, TCP_WRITE_FLAG_COPY);
            if (err == ERR_OK) {
                s->ctx->total_rx_bytes.fetch_add(static_cast<uint64_t>(len), std::memory_order_relaxed);
                tcp_output(s->pcb);
            } else {
                close_tcp_session(s, true);
                return;
            }
        } else if (n == 0) {
            bp.dl.refund(allowed);
            s->remote_eof_received = true;
            if (s->local_fin_received && s->tx_queue.empty()) {
                close_tcp_session(s, false);
            } else if (s->pcb) {
                tcp_shutdown(s->pcb, 0, 1);
            }
            return;
        } else {
            if (errno == EAGAIN || errno == EWOULDBLOCK) {
                bp.dl.refund(allowed);
                break;
            }
            close_tcp_session(s, true);
            return;
        }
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
        drain_tcp_tx(s, monotonic_ns());
        return ERR_OK;
    }

    if (s->tx_queue.size() + p->tot_len > MAX_TCP_TX_QUEUE_BYTES) {
        // Tell lwIP to keep pbuf and retry later via poll, creating genuine TCP rwnd backpressure
        return ERR_MEM;
    }

    for (struct pbuf *q = p; q != nullptr; q = q->next) {
        const auto *bytes = static_cast<const uint8_t *>(q->payload);
        s->tx_queue.insert(s->tx_queue.end(), bytes, bytes + q->len);
    }
    pbuf_free(p);

    drain_tcp_tx(s, monotonic_ns());
    return ERR_OK;
}

err_t tcp_sent_cb(void *arg, struct tcp_pcb *pcb, u16_t len) {
    auto *s = static_cast<TcpSession *>(arg);
    if (!s || s->closed) return ERR_OK;
    drain_tcp_rx(s, monotonic_ns());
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
    int64_t now_ns = monotonic_ns();
    drain_tcp_tx(s, now_ns);
    if (!s->closed) drain_tcp_rx(s, now_ns);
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
    if (is_uid_blocked(ctx, uid)) {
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
    // Clamp upstream socket receive buffer to avoid kernel-level mega bursts
    int rcvbuf = 32768;
    setsockopt(sock_fd, SOL_SOCKET, SO_RCVBUF, &rcvbuf, sizeof(rcvbuf));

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
    s->connecting = (rc < 0 && errno == EINPROGRESS);
    s->created_ns = monotonic_ns();
    s->uid = uid;

    struct epoll_event ev {};
    ev.events = EPOLLERR | EPOLLHUP | EPOLLRDHUP | (s->connecting ? EPOLLOUT : EPOLLIN);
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
    tcp_poll(pcb, tcp_poll_cb, 2);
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

void drain_udp_tx(UdpSession *s, int64_t now_ns) {
    if (!s || s->closed || s->sock_fd < 0) return;
    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);

    while (!s->tx_queue.empty()) {
        const UdpPacket &pkt = s->tx_queue.front();
        // Fast-path DNS (port 53) without bandwidth throttling
        if (pkt.port != 53 && bp.ul.rate_bps() > 0) {
            if (!bp.ul.try_consume_exact(pkt.data.size(), now_ns)) {
                break;
            }
        }

        struct sockaddr_storage ss {};
        socklen_t len = 0;
        if (ip_addr_to_sockaddr(&pkt.addr, pkt.port, &ss, &len)) {
            ssize_t sent = sendto(s->sock_fd, pkt.data.data(), pkt.data.size(), 0,
                                  reinterpret_cast<struct sockaddr *>(&ss), len);
            if (sent > 0) {
                s->ctx->total_tx_bytes.fetch_add(static_cast<uint64_t>(sent), std::memory_order_relaxed);
            } else if (errno == EAGAIN || errno == EWOULDBLOCK) {
                if (pkt.port != 53 && bp.ul.rate_bps() > 0) {
                    bp.ul.refund(pkt.data.size());
                }
                break;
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
    if (s->ctx->block_quic_udp443 && (dest_port == 443 || port == 443)) {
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
    drain_udp_tx(s, s->last_active_ns);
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

    u16_t dest_port = pcb->local_port;
    if (ctx->block_quic_udp443 && (dest_port == 443 || port == 443)) {
        udp_recv(pcb, udp_drop_recv_cb, ctx);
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
    if (is_uid_blocked(ctx, uid)) {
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

void handle_udp_socket_readable(UdpSession *s, int64_t now_ns) {
    if (!s || s->closed || s->sock_fd < 0 || !s->pcb) return;
    BucketPair &bp = buckets_for_uid(s->ctx, s->uid);
    uint8_t buf[65536];

    for (int iter = 0; iter < 16; ++iter) {
        if (s->closed || !s->pcb) break;

        struct sockaddr_storage from_ss {};
        socklen_t from_len = sizeof(from_ss);
        ssize_t n = recvfrom(s->sock_fd, buf, sizeof(buf), 0,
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

        s->last_active_ns = now_ns;

        // DNS bypasses download rate-limit; non-DNS UDP uses TokenBucket tail-drop
        if (from_port != 53 && bp.dl.rate_bps() > 0) {
            if (!bp.dl.try_consume_exact(static_cast<size_t>(n), now_ns)) {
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
            s->ctx->total_rx_bytes.fetch_add(static_cast<uint64_t>(n), std::memory_order_relaxed);
        }
        pbuf_free(q);
    }
}

void apply_pending_config(VpnEngineContext *ctx, int64_t now_ns) {
    RuntimeConfig snapshot;
    {
        std::lock_guard<std::mutex> lock(ctx->config_mutex);
        if (ctx->desired_config.version == ctx->applied_config_version) return;
        snapshot = ctx->desired_config;
        ctx->applied_config_version = snapshot.version;
    }

    ctx->global_buckets.dl.update_rate(snapshot.global_dl_bps, now_ns);
    ctx->global_buckets.ul.update_rate(snapshot.global_ul_bps, now_ns);
    ctx->block_quic_udp443 = snapshot.block_quic_udp443;
    ctx->has_per_uid_rules = !snapshot.per_uid_limits.empty();

    LOGI("apply_pending_config: applied global_dl=%llu, global_ul=%llu, quic=%d",
         (unsigned long long)snapshot.global_dl_bps,
         (unsigned long long)snapshot.global_ul_bps,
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

    // Immediately terminate active sessions belonging to newly blocked UIDs
    if (!ctx->blocked_uids.empty()) {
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
    uint8_t buf[65536];
    for (int i = 0; i < 64; ++i) {
        ssize_t n = read(ctx->tun_fd, buf, sizeof(buf));
        if (n < 0) {
            if (errno == EAGAIN || errno == EWOULDBLOCK) break;
            if (errno == EINTR) continue;
            LOGE("TUN read failed: errno=%d", errno);
            ctx->stop_requested.store(true);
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

int compute_epoll_timeout_ms(VpnEngineContext *ctx, int64_t now_ns, int64_t next_tcp_tmr_ns) {
    int64_t wait_ns = next_tcp_tmr_ns - now_ns;
    if (wait_ns < 0) wait_ns = 0;

    for (TcpSession *s : ctx->tcp_sessions) {
        if (s->closed || s->connecting) continue;
        BucketPair &bp = buckets_for_uid(ctx, s->uid);
        if (!s->rx_epoll_enabled && !s->remote_eof_received && s->pcb && tcp_sndbuf(s->pcb) > 0 && bp.dl.rate_bps() > 0) {
            int64_t dl_wait = bp.dl.nanos_until_available(now_ns, 1);
            if (dl_wait < wait_ns) wait_ns = dl_wait;
        }
        if (!s->tx_epoll_enabled && !s->tx_queue.empty() && bp.ul.rate_bps() > 0) {
            int64_t ul_wait = bp.ul.nanos_until_available(now_ns, 1);
            if (ul_wait < wait_ns) wait_ns = ul_wait;
        }
    }

    for (UdpSession *s : ctx->udp_sessions) {
        if (s->closed || s->tx_queue.empty()) continue;
        BucketPair &bp = buckets_for_uid(ctx, s->uid);
        if (bp.ul.rate_bps() > 0) {
            int64_t ul_wait = bp.ul.nanos_until_available(now_ns, s->tx_queue.front().data.size());
            if (ul_wait < wait_ns) wait_ns = ul_wait;
        }
    }

    int64_t ms = (wait_ns + 999999LL) / 1000000LL;
    if (ms < 1 && wait_ns > 0) ms = 1;
    if (ms > 250) ms = 250;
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
    JNIEnv * /* env */,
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
    IP4_ADDR(&ip4, 10, 0, 0, 2);
    IP4_ADDR(&mask4, 255, 255, 255, 255);
    IP4_ADDR(&gw4, 10, 0, 0, 1);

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
        now_ns = monotonic_ns();
        int timeout_ms = compute_epoll_timeout_ms(ctx, now_ns, next_tcp_tmr_ns);
        int nfds = epoll_wait(ctx->epoll_fd, events, MAX_EPOLL_EVENTS, timeout_ms);
        if (nfds < 0) {
            if (errno == EINTR) continue;
            break;
        }

        now_ns = monotonic_ns();

        for (int i = 0; i < nfds; ++i) {
            auto *tag = static_cast<EpollTag *>(events[i].data.ptr);
            uint32_t ev = events[i].events;
            if (!tag) continue;

            switch (tag->kind) {
                case EpollTag::Kind::WAKE: {
                    uint64_t val = 0;
                    while (read(ctx->wake_fd, &val, sizeof(val)) > 0) {}
                    apply_pending_config(ctx, now_ns);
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
                        drain_tcp_rx(s, now_ns);
                    }
                    if (!s->closed && (ev & EPOLLOUT)) {
                        drain_tcp_tx(s, now_ns);
                    }
                    if (!s->closed && (ev & (EPOLLERR | EPOLLHUP))) {
                        close_tcp_session(s, true);
                    }
                    break;
                }
                case EpollTag::Kind::UDP: {
                    auto *s = static_cast<UdpSession *>(tag->ptr);
                    if (!s || s->closed) break;
                    if (ev & EPOLLIN) {
                        handle_udp_socket_readable(s, now_ns);
                    }
                    if (!s->closed && (ev & (EPOLLERR | EPOLLHUP))) {
                        close_udp_session(s);
                    }
                    break;
                }
            }
        }

        // Re-wake throttled TCP sessions whose TokenBucket refilled
        std::vector<TcpSession *> active_tcp(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
        for (TcpSession *s : active_tcp) {
            if (s->closed || s->connecting) continue;
            BucketPair &bp = buckets_for_uid(ctx, s->uid);
            if (!s->rx_epoll_enabled && !s->remote_eof_received && s->pcb && tcp_sndbuf(s->pcb) > 0) {
                if (bp.dl.rate_bps() == 0 || bp.dl.nanos_until_available(now_ns, 1) == 0) {
                    drain_tcp_rx(s, now_ns);
                }
            }
            if (!s->closed && !s->tx_epoll_enabled && !s->tx_queue.empty()) {
                if (bp.ul.rate_bps() == 0 || bp.ul.nanos_until_available(now_ns, 1) == 0) {
                    drain_tcp_tx(s, now_ns);
                }
            }
        }

        // Re-drain queued UDP datagrams whose upload bucket refilled
        std::vector<UdpSession *> active_udp(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
        for (UdpSession *s : active_udp) {
            if (!s->closed && !s->tx_queue.empty()) {
                drain_udp_tx(s, now_ns);
            }
        }

        if (now_ns >= next_tcp_tmr_ns) {
            tcp_tmr();
            next_tcp_tmr_ns = now_ns + TCP_TIMER_INTERVAL_NS;
        }

        if (now_ns >= next_slow_tmr_ns) {
            ip_reass_tmr();
            ip6_reass_tmr();
            nd6_tmr();
            std::vector<TcpSession *> tcp_check(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
            for (TcpSession *s : tcp_check) {
                if (!s->closed && s->connecting && (now_ns - s->created_ns) > 10LL * 1000LL * 1000LL * 1000LL) {
                    close_tcp_session(s, true);
                }
            }
            std::vector<UdpSession *> udp_check(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
            for (UdpSession *s : udp_check) {
                if (!s->closed && (now_ns - s->last_active_ns) > UDP_IDLE_TIMEOUT_NS) {
                    close_udp_session(s);
                }
            }
            next_slow_tmr_ns = now_ns + SLOW_TIMER_INTERVAL_NS;
        }

        flush_pending_deletes(ctx);
    }

    // Cleanup remaining sessions
    std::vector<TcpSession *> rem_tcp(ctx->tcp_sessions.begin(), ctx->tcp_sessions.end());
    for (TcpSession *s : rem_tcp) close_tcp_session(s, true);
    std::vector<UdpSession *> rem_udp(ctx->udp_sessions.begin(), ctx->udp_sessions.end());
    for (UdpSession *s : rem_udp) close_udp_session(s);
    flush_pending_deletes(ctx);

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

    LOGI("Native VPN engine loop stopped");
    return 0;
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
