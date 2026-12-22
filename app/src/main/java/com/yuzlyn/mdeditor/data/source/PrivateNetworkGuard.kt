// Adapted from radiumCN/inkwell d0f858f. MIT, see licenses/inkwell-MIT.txt.
package com.yuzlyn.mdeditor.data.source

import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response

internal fun OkHttpClient.Builder.guardPrivateNetwork(): OkHttpClient.Builder {
    val guard = PrivateNetworkGuardInterceptor()
    return dns(PrivateNetworkGuardDns()).addInterceptor(guard).addNetworkInterceptor(guard)
}

internal class PrivateNetworkGuardDns(private val delegate: Dns = Dns.SYSTEM) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val resolved = delegate.lookup(hostname)
        // 全部过滤掉才算拒绝。只要有一个公网地址就放行，但**只把公网那些交给 OkHttp** ——
        // 否则一个既解析到公网又解析到内网的域名，仍可能被连到内网那条上。
        val public = resolved.filterNot { it.isPrivate() }
        if (public.isEmpty()) {
            throw UnknownHostException("拒绝访问内网地址: $hostname")
        }
        return public
    }
}

/**
 * [PrivateNetworkGuardDns] 的补位：OkHttp 遇到 IP 字面量的 host **根本不调 Dns.lookup** （RouteSelector 里
 * `canParseAsIpAddress` 成立就直接 `InetAddress.getByName`）。于是书源直接写
 * `http://192.168.1.1/`、`http://2130706433/`（=127.0.0.1），或公网地址 302 到内网 IP， 全都从 DNS 层旁边绕过去了 ——
 * 而那正是这套拦截最该挡住的目标。
 *
 * 同一个实例挂两处：
 * - **应用拦截器**：首跳还没建连，按 URL 里的 IP 字面量拦，一个包都不发；
 * - **网络拦截器**：每一跳（含重定向）都会经过，此时连接已建好，查**真正连上的那个 IP**。 请求还没写出去，内网服务收不到任何内容。
 *
 * 走代理时连的是代理而不是目标，不能拿代理地址判（系统代理设在本机 127.0.0.1 很常见）， 只看目标 host 是不是内网 IP 字面量。
 */
private class PrivateNetworkGuardInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val route = chain.connection()?.route()
        val target =
            if (route != null && route.proxy.type() == Proxy.Type.DIRECT) {
                route.socketAddress.address
            } else {
                ipLiteralOf(request.url.host)
            }
        if (target != null && target.isPrivate()) {
            throw UnknownHostException("拒绝访问内网地址: ${request.url.host}")
        }
        return chain.proceed(request)
    }
}

internal fun isPrivateNetworkLiteral(host: String): Boolean {
    val h = host.trim('[', ']')
    if (
        h.equals("localhost", ignoreCase = true) ||
            h.endsWith(".localhost", ignoreCase = true) ||
            h.endsWith(".local", ignoreCase = true)
    ) {
        return true
    }
    return ipLiteralOf(h)?.isPrivate() == true
}

/**
 * host 是 IP 字面量时返回对应地址，否则 null。判定与 OkHttp 的 `canParseAsIpAddress` 一致 （含冒号的当 IPv6，纯数字和点的当 IPv4 —— 包括
 * `2130706433` 这种单整数写法）， 否则会出现「OkHttp 当 IP 直连、这里当域名放过」的缝。
 */
private fun ipLiteralOf(host: String): InetAddress? {
    if (!IP_LITERAL.matches(host)) return null
    return try {
        InetAddress.getByName(host)
    } catch (_: UnknownHostException) {
        null
    }
}

private val IP_LITERAL = Regex("([0-9a-fA-F]*:[0-9a-fA-F:.]*)|([\\d.]+)")

/**
 * 是否属于「不该让第三方书源碰」的地址段。
 *
 * 直接用 JDK 的判定，别自己拆 IP 字符串 —— IPv6、IPv4-mapped、各种简写形式手写必漏。 `isSiteLocalAddress` 覆盖
 * 10/8、172.16/12、192.168/16；回环、链路本地（169.254/16 与 fe80::）、 任意地址（0.0.0.0）、多播各有专门判定。
 */
internal fun InetAddress.isPrivate(): Boolean =
    isLoopbackAddress ||
        isAnyLocalAddress ||
        isLinkLocalAddress ||
        isSiteLocalAddress ||
        isMulticastAddress ||
        // 100.64/10 运营商级 NAT，以及 IPv6 唯一本地地址 fc00::/7 —— JDK 没有现成判定
        isCarrierGradeNat() ||
        isUniqueLocalIpv6()

private fun InetAddress.isCarrierGradeNat(): Boolean {
    val b = address
    return b.size == 4 && (b[0].toInt() and 0xFF) == 100 && (b[1].toInt() and 0xFF) in 64..127
}

private fun InetAddress.isUniqueLocalIpv6(): Boolean {
    val b = address
    return b.size == 16 && (b[0].toInt() and 0xFE) == 0xFC
}
