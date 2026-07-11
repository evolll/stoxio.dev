package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.http.ExternalUrlTarget
import java.net.InetAddress
import java.net.UnknownHostException
import org.apache.hc.client5.http.DnsResolver
import org.apache.hc.client5.http.SystemDefaultDnsResolver
import org.springframework.stereotype.Component

/**
 * Pins validated external addresses for the lifetime of one synchronous request.
 *
 * @author RollW
 */
@Component
class PinnedDnsRoutingImpl : PinnedDnsRouting, DnsResolver {
    private val pinnedTarget = ThreadLocal<ExternalUrlTarget?>()

    override fun <T> withPinnedTarget(target: ExternalUrlTarget, action: () -> T): T {
        val previous = pinnedTarget.get()
        pinnedTarget.set(target)
        return try {
            action()
        } finally {
            if (previous == null) {
                pinnedTarget.remove()
            } else {
                pinnedTarget.set(previous)
            }
        }
    }

    override fun resolve(host: String): Array<InetAddress> {
        val target = pinnedTarget.get() ?: return SystemDefaultDnsResolver.INSTANCE.resolve(host)
        if (!host.equals(target.uri.host, ignoreCase = true)) {
            throw UnknownHostException("Pinned request may resolve only its validated target host.")
        }
        return target.addresses.toTypedArray()
    }

    override fun resolveCanonicalHostname(host: String): String {
        val target = pinnedTarget.get() ?: return SystemDefaultDnsResolver.INSTANCE.resolveCanonicalHostname(host)
        if (!host.equals(target.uri.host, ignoreCase = true)) {
            throw UnknownHostException("Pinned request may resolve only its validated target host.")
        }
        return host
    }
}
