cmake_minimum_required(VERSION 3.22.1)
project(speedvpn C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(LWIP_DIR ${CMAKE_CURRENT_SOURCE_DIR}/third_party/lwip)

set(LWIP_SOURCES
    ${LWIP_DIR}/src/core/def.c
    ${LWIP_DIR}/src/core/inet_chksum.c
    ${LWIP_DIR}/src/core/init.c
    ${LWIP_DIR}/src/core/ip.c
    ${LWIP_DIR}/src/core/mem.c
    ${LWIP_DIR}/src/core/memp.c
    ${LWIP_DIR}/src/core/netif.c
    ${LWIP_DIR}/src/core/pbuf.c
    ${LWIP_DIR}/src/core/stats.c
    ${LWIP_DIR}/src/core/sys.c
    ${LWIP_DIR}/src/core/tcp.c
    ${LWIP_DIR}/src/core/tcp_in.c
    ${LWIP_DIR}/src/core/tcp_out.c
    ${LWIP_DIR}/src/core/timeouts.c
    ${LWIP_DIR}/src/core/udp.c
    ${LWIP_DIR}/src/core/ipv4/icmp.c
    ${LWIP_DIR}/src/core/ipv4/ip4.c
    ${LWIP_DIR}/src/core/ipv4/ip4_addr.c
    ${LWIP_DIR}/src/core/ipv4/ip4_frag.c
    ${LWIP_DIR}/src/core/ipv6/icmp6.c
    ${LWIP_DIR}/src/core/ipv6/inet6.c
    ${LWIP_DIR}/src/core/ipv6/ip6.c
    ${LWIP_DIR}/src/core/ipv6/ip6_addr.c
    ${LWIP_DIR}/src/core/ipv6/ip6_frag.c
    ${LWIP_DIR}/src/core/ipv6/mld6.c
    ${LWIP_DIR}/src/core/ipv6/nd6.c
    ${LWIP_DIR}/src/ports/lib/mem.c
    ${LWIP_DIR}/src/ports/unix/lib/sys_arch.c
)

add_library(lwip STATIC ${LWIP_SOURCES})

target_include_directories(lwip PUBLIC
    ${LWIP_DIR}/src/include
    ${LWIP_DIR}/src/ports/include
)

target_compile_definitions(lwip PUBLIC
    FD_SET_DEFINED
    SOCKLEN_T_DEFINED
)

target_compile_options(lwip PRIVATE
    -O2
    -Wno-unused-parameter
    -Wno-sign-compare
)

add_library(speedvpn SHARED
    vpn_engine.cpp
)

target_include_directories(speedvpn PRIVATE
    ${LWIP_DIR}/src/include
    ${LWIP_DIR}/src/ports/include
)

find_library(log-lib log)

target_link_libraries(speedvpn
    lwip
    ${log-lib}
)

target_compile_definitions(speedvpn PRIVATE
    $<$<NOT:$<CONFIG:Debug>>:NDEBUG>
)

target_compile_options(speedvpn PRIVATE
    -O2
    -Wall
    -Wextra
    -Wno-unused-parameter
)
