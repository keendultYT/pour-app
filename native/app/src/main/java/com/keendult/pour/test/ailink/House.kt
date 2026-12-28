package com.keendult.pour.test.ailink

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress

/** 같은 와이파이의 PC가 찾아올 이 폰의 주소를 알려 줌 */
fun interface House { fun watch(f: (InetAddress?) -> Unit) }

class WifiHouse(private val ctx: Context) : House {
    override fun watch(f: (InetAddress?) -> Unit) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        // 와이파이나 랜선만. 모바일 데이터나 VPN 주소로는 열지 않음 (기본 요청이 VPN을 빼 줌)
        val q = NetworkRequest.Builder().apply { if (Build.VERSION.SDK_INT >= 30) clearCapabilities() }.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        cm.registerNetworkCallback(q, object : ConnectivityManager.NetworkCallback() {
            private var now: Network? = null
            override fun onLinkPropertiesChanged(n: Network, p: LinkProperties) { val a = p.linkAddresses.map { it.address }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }; if (a != null) { now = n; f(a) } else if (now == n) f(null) }
            override fun onLost(n: Network) { if (now == n) { now = null; f(null) } }
        })
    }
}
