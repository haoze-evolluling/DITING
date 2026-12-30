package com.haoze.diting.server

import android.content.Context
import java.io.File

/**
 * 服务器模式的 Root 重定向脚本生成器。
 *
 * 入站（局域网）部分把配置的对外端口重定向到内核监听端口；本机接管部分移植自 BlockAds
 * 7.2.1 的 `IptablesManager`（GPL-3.0）：
 * - `nat OUTPUT` 自定义链把本机 UDP/TCP 53 重定向到内核监听端口；
 * - `filter OUTPUT` 可选拒绝 TCP 853，迫使应用回退到普通 DNS；
 * - 临时关闭系统 Private DNS，停止时恢复原值；
 * - 放行同时运行的 VPN 应用 UID：代理类 VPN 自己的上游 DNS 也走本机 socket，
 *   若被重定向回内核，内核的上游查询又进入 VPN 隧道，会形成解析环路。
 *
 * 脚本由 [ServerPortRedirect] 以 `su -c sh <script>` 启动，并在 su 会话中
 * 阻塞读取 stdin。App 进程退出后 stdin 关闭，EXIT trap 会拆除全部规则并
 * 恢复 Private DNS，避免把 DNS 指向已经退出的端口。
 */
internal object ServerRootScript {
    private const val DNS_CHAIN = "DITING_LOCAL_DNS"
    private const val DOT_CHAIN = "DITING_LOCAL_DOT"

    private const val PRIVATE_DNS_FILE = "server_private_dns.state"

    fun stateFile(context: Context): File = File(context.filesDir, PRIVATE_DNS_FILE)

    fun build(
        port: Int,
        publicPort: Int,
        localPort: Int,
        appUid: Int,
        vpnUid: Int,
        localTakeover: Boolean,
        blockDot: Boolean,
        stateFile: String,
    ): String = """
        #!/system/bin/sh
        PORT=$port
        PUBLIC_PORT=$publicPort
        LOCAL_PORT=$localPort
        APP_UID=$appUid
        VPN_UID=$vpnUid
        LOCAL=${if (localTakeover) 1 else 0}
        IPV6_NAT=0
        BLOCK_DOT=${if (blockDot) 1 else 0}
        STATE_FILE=${ServerRoot.shellQuote(stateFile)}

        add_lan_rule() {
            "${'$'}1" -t nat -C PREROUTING -p "${'$'}2" --dport "${'$'}PUBLIC_PORT" -j REDIRECT --to-ports "${'$'}PORT" 2>/dev/null ||
                "${'$'}1" -t nat -I PREROUTING -p "${'$'}2" --dport "${'$'}PUBLIC_PORT" -j REDIRECT --to-ports "${'$'}PORT" 2>/dev/null
        }

        del_lan_rule() {
            while "${'$'}1" -t nat -C PREROUTING -p "${'$'}2" --dport "${'$'}PUBLIC_PORT" -j REDIRECT --to-ports "${'$'}PORT" 2>/dev/null; do
                "${'$'}1" -t nat -D PREROUTING -p "${'$'}2" --dport "${'$'}PUBLIC_PORT" -j REDIRECT --to-ports "${'$'}PORT" 2>/dev/null || break
            done
        }

        remove_local() {
            iptables -t nat -D OUTPUT -j $DNS_CHAIN 2>/dev/null
            iptables -t nat -F $DNS_CHAIN 2>/dev/null
            iptables -t nat -X $DNS_CHAIN 2>/dev/null
            iptables -t filter -D OUTPUT -j $DOT_CHAIN 2>/dev/null
            iptables -t filter -F $DOT_CHAIN 2>/dev/null
            iptables -t filter -X $DOT_CHAIN 2>/dev/null
            if command -v ip6tables >/dev/null 2>&1; then
                ip6tables -t nat -D OUTPUT -j $DNS_CHAIN 2>/dev/null
                ip6tables -t nat -F $DNS_CHAIN 2>/dev/null
                ip6tables -t nat -X $DNS_CHAIN 2>/dev/null
                ip6tables -t filter -D OUTPUT -j $DOT_CHAIN 2>/dev/null
                ip6tables -t filter -F $DOT_CHAIN 2>/dev/null
                ip6tables -t filter -X $DOT_CHAIN 2>/dev/null
            fi
        }

        restore_private_dns() {
            [ -f "${'$'}STATE_FILE" ] || return 0
            previous="${'$'}(cat "${'$'}STATE_FILE" 2>/dev/null)"
            current="${'$'}(settings get global private_dns_mode 2>/dev/null | tr -d '\r' | tail -n 1)"
            case "${'$'}previous" in
                off|opportunistic|hostname)
                    case "${'$'}current" in
                        off|null|'')
                            settings put global private_dns_mode "${'$'}previous" >/dev/null 2>&1
                            ;;
                    esac
                    ;;
            esac
            rm -f "${'$'}STATE_FILE" 2>/dev/null
        }

        cleanup() {
            remove_local
            if [ "${'$'}PUBLIC_PORT" != "${'$'}PORT" ]; then
                del_lan_rule iptables udp
                del_lan_rule iptables tcp
                if command -v ip6tables >/dev/null 2>&1; then
                    del_lan_rule ip6tables udp
                    del_lan_rule ip6tables tcp
                fi
            fi
            restore_private_dns
        }
        trap cleanup EXIT INT TERM HUP

        add_local() {
            iptables -t nat -N $DNS_CHAIN 2>/dev/null
            iptables -t nat -F $DNS_CHAIN 2>/dev/null
            iptables -t nat -C OUTPUT -j $DNS_CHAIN 2>/dev/null ||
                iptables -t nat -I OUTPUT 1 -j $DNS_CHAIN 2>/dev/null || return 1
            iptables -t nat -A $DNS_CHAIN -m owner --uid-owner "${'$'}APP_UID" -j RETURN 2>/dev/null || return 1
            if [ "${'$'}VPN_UID" -ge 0 ]; then
                iptables -t nat -A $DNS_CHAIN -m owner --uid-owner "${'$'}VPN_UID" -j RETURN 2>/dev/null
            fi
            iptables -t nat -A $DNS_CHAIN -p udp --dport 53 -j REDIRECT --to-ports "${'$'}LOCAL_PORT" 2>/dev/null || return 1
            iptables -t nat -A $DNS_CHAIN -p tcp --dport 53 -j REDIRECT --to-ports "${'$'}LOCAL_PORT" 2>/dev/null || return 1
            iptables -t nat -C $DNS_CHAIN -p udp --dport 53 -j REDIRECT --to-ports "${'$'}LOCAL_PORT" 2>/dev/null || return 1

            if command -v ip6tables >/dev/null 2>&1; then
                ip6tables -t nat -N $DNS_CHAIN 2>/dev/null
                ip6tables -t nat -F $DNS_CHAIN 2>/dev/null
                if ip6tables -t nat -C OUTPUT -j $DNS_CHAIN 2>/dev/null ||
                    ip6tables -t nat -I OUTPUT 1 -j $DNS_CHAIN 2>/dev/null; then
                    ip6tables -t nat -A $DNS_CHAIN -m owner --uid-owner "${'$'}APP_UID" -j RETURN 2>/dev/null
                    if [ "${'$'}VPN_UID" -ge 0 ]; then
                        ip6tables -t nat -A $DNS_CHAIN -m owner --uid-owner "${'$'}VPN_UID" -j RETURN 2>/dev/null
                    fi
                    ip6tables -t nat -A $DNS_CHAIN -p udp --dport 53 -j REDIRECT --to-ports "${'$'}LOCAL_PORT" 2>/dev/null
                    ip6tables -t nat -A $DNS_CHAIN -p tcp --dport 53 -j REDIRECT --to-ports "${'$'}LOCAL_PORT" 2>/dev/null
                    if ip6tables -t nat -C $DNS_CHAIN -p udp --dport 53 -j REDIRECT --to-ports "${'$'}LOCAL_PORT" 2>/dev/null; then
                        IPV6_NAT=1
                    fi
                fi
            fi
            return 0
        }

        add_dot_block() {
            iptables -t filter -N $DOT_CHAIN 2>/dev/null
            iptables -t filter -F $DOT_CHAIN 2>/dev/null
            iptables -t filter -C OUTPUT -j $DOT_CHAIN 2>/dev/null ||
                iptables -t filter -I OUTPUT 1 -j $DOT_CHAIN 2>/dev/null || return 0
            iptables -t filter -A $DOT_CHAIN -m owner --uid-owner "${'$'}APP_UID" -j RETURN 2>/dev/null
            if [ "${'$'}VPN_UID" -ge 0 ]; then
                iptables -t filter -A $DOT_CHAIN -m owner --uid-owner "${'$'}VPN_UID" -j RETURN 2>/dev/null
            fi
            iptables -t filter -A $DOT_CHAIN -p tcp --dport 853 -j REJECT 2>/dev/null

            if command -v ip6tables >/dev/null 2>&1; then
                ip6tables -t filter -N $DOT_CHAIN 2>/dev/null
                ip6tables -t filter -F $DOT_CHAIN 2>/dev/null
                if ip6tables -t filter -C OUTPUT -j $DOT_CHAIN 2>/dev/null ||
                    ip6tables -t filter -I OUTPUT 1 -j $DOT_CHAIN 2>/dev/null; then
                    ip6tables -t filter -A $DOT_CHAIN -m owner --uid-owner "${'$'}APP_UID" -j RETURN 2>/dev/null
                    if [ "${'$'}VPN_UID" -ge 0 ]; then
                        ip6tables -t filter -A $DOT_CHAIN -m owner --uid-owner "${'$'}VPN_UID" -j RETURN 2>/dev/null
                    fi
                    ip6tables -t filter -A $DOT_CHAIN -p tcp --dport 853 -j REJECT 2>/dev/null
                fi
            fi
        }

        enable_local() {
            previous="${'$'}(settings get global private_dns_mode 2>/dev/null | tr -d '\r' | tail -n 1)"
            case "${'$'}previous" in
                off|opportunistic|hostname) ;;
                *) previous=opportunistic ;;
            esac
            printf '%s' "${'$'}previous" > "${'$'}STATE_FILE" 2>/dev/null
            settings put global private_dns_mode off >/dev/null 2>&1

            if ! add_local; then
                remove_local
                restore_private_dns
                LOCAL=0
                return 1
            fi
            if [ "${'$'}BLOCK_DOT" = "1" ]; then
                add_dot_block
            fi
            cmd netd resolver flushdefaultif >/dev/null 2>&1
            ndc resolver flushdefaultif >/dev/null 2>&1
            ip -4 route flush cache >/dev/null 2>&1
            return 0
        }

        if [ "${'$'}PUBLIC_PORT" != "${'$'}PORT" ]; then
            add_lan_rule iptables udp
            add_lan_rule iptables tcp
            if command -v ip6tables >/dev/null 2>&1; then
                add_lan_rule ip6tables udp
                add_lan_rule ip6tables tcp
            fi

            iptables -t nat -C PREROUTING -p udp --dport "${'$'}PUBLIC_PORT" -j REDIRECT --to-ports "${'$'}PORT" 2>/dev/null || {
                echo "APPLY_FAILED"
                exit 4
            }
        fi

        if [ "${'$'}LOCAL" = "1" ]; then
            enable_local || true
        fi

        if [ "${'$'}LOCAL" = "1" ]; then
            iptables -t nat -C OUTPUT -j $DNS_CHAIN 2>/dev/null || {
                echo "APPLY_FAILED"
                exit 4
            }
        fi

        echo "READY ${'$'}LOCAL ${'$'}IPV6_NAT"
        while read line; do :; done
    """.trimIndent()

    fun recover(previousPrivateDns: String, stateFile: String): String {
        val value = when (previousPrivateDns) {
            "off", "opportunistic", "hostname" -> previousPrivateDns
            else -> return ""
        }
        return "settings put global private_dns_mode ${ServerRoot.shellQuote(value)}" +
            " >/dev/null 2>&1 && rm -f ${ServerRoot.shellQuote(stateFile)}"
    }
}
