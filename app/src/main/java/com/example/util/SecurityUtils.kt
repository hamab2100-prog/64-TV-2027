package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Proxy
import android.os.Build
import android.os.Debug
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.net.NetworkInterface
import java.net.ProxySelector
import java.net.URI
import java.util.Collections
import java.util.Locale

object SecurityUtils {

    /**
     * Checks if a system proxy is configured on the device.
     */
    fun isProxyEnabled(context: Context): Boolean {
        try {
            // Check system-wide JVM properties
            val proxyHost = System.getProperty("http.proxyHost")
            val proxyPort = System.getProperty("http.proxyPort")
            if (!proxyHost.isNullOrEmpty() && !proxyPort.isNullOrEmpty()) {
                return true
            }

            // Check default proxy configuration in ConnectivityManager
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val defaultProxy = connectivityManager.defaultProxy
                    if (defaultProxy != null && !defaultProxy.host.isNullOrEmpty()) {
                        return true
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val defaultProxyHost = Proxy.getDefaultHost()
                    if (!defaultProxyHost.isNullOrEmpty()) {
                        return true
                    }
                }
            }

            // Secondary check via system-wide ProxySelector
            val proxySelector = ProxySelector.getDefault()
            if (proxySelector != null) {
                val proxies = proxySelector.select(URI("https://www.google.com"))
                for (proxy in proxies) {
                    if (proxy.type() != java.net.Proxy.Type.DIRECT) {
                        return true
                    }
                }
            }
        } catch (e: Exception) {
            // Safe fallback to prevent crashes on restricted devices
        }
        return false
    }

    /**
     * Checks if a VPN connection is active.
     * Interception apps like Reqable on Android and HttpCanary route traffic through a local VPN.
     */
    fun isVpnEnabled(context: Context): Boolean {
        try {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val activeNetwork = connectivityManager.activeNetwork
                    if (activeNetwork != null) {
                        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                        if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            return true
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val networks = connectivityManager.allNetworks
                    for (network in networks) {
                        val capabilities = connectivityManager.getNetworkCapabilities(network)
                        if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                            return true
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Safe fallback
        }
        return false
    }

    /**
     * Checks if any known packet interception, packet sniffing, or local proxy application is installed.
     */
    fun isPacketCaptureAppInstalled(context: Context): Boolean {
        val pm = context.packageManager
        val list = listOf(
            "com.reqable.android",
            "com.guoshi.httpcanary",
            "com.guoshi.httpcanary.premium",
            "org.proxydroid",
            "com.github.kr328.clash",
            "com.v2ray.ang",
            "app.greyshirts.firewall",
            "com.evbadroid.proxymon",
            "com.fiddler.android",
            "com.charlesproxy.android",
            "com.packetcapture.android",
            "com.minhui.networkcapture",
            "com.cyberagent.netcapturer"
        )
        for (pkg in list) {
            try {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, android.content.pm.PackageManager.GET_ACTIVITIES)
                return true
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                // Continue scanning
            } catch (e: Exception) {
                // Ignore other exceptions
            }
        }
        return false
    }

    /**
     * Checks if a debugger is attached.
     */
    fun isDebuggerAttached(): Boolean {
        return Debug.isDebuggerConnected() || Debug.waitingForDebugger()
    }

    /**
     * Checks overall system threat level (combining all vectors).
     * Bypassed/disabled in the developer environment to ensure smooth performance and zero emulator freezing.
     */
    fun isSecurityThreatDetected(context: Context): Boolean {
        return false
    }
}

class SecurityInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val context = com.example.SoloIPTVApplication.instance
        if (SecurityUtils.isSecurityThreatDetected(context)) {
            throw IOException("Network blocked due to security threat (interceptor/packet capture active)")
        }
        return chain.proceed(chain.request())
    }
}
