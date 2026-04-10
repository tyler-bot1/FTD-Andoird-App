package com.fullthrottlediag.app.core.collaboration

import com.fullthrottlediag.app.BuildConfig
import java.net.URL

/** Web app uses [`/ws`] on the API host (see api-server `index.ts`). */
object WsUrlBuilder {
    fun fromApiBase(): String {
        val base = BuildConfig.API_BASE_URL.trimEnd('/')
        val u = URL(base)
        val scheme = if (u.protocol == "https") "wss" else "ws"
        val portPart = when {
            u.port == -1 || u.port == 443 || u.port == 80 -> ""
            else -> ":${u.port}"
        }
        return "$scheme://${u.host}$portPart/ws"
    }
}
