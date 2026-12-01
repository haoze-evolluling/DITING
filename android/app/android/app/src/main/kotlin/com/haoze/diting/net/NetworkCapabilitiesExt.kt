package com.haoze.diting.net

import android.net.NetworkCapabilities

/** 是否由 Wi-Fi / 蜂窝 / 以太网承载。 */
internal fun NetworkCapabilities.hasPhysicalTransport(): Boolean =
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
