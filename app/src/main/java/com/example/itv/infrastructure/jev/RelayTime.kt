package com.example.itv.infrastructure.jev

import com.example.itv.domain.jev.JevContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The deployed relay returns a non-cacheable HTTP Date on its public health route. */
internal fun JevContext.captureForRelay(healthUrl: URL): JevContext {
    val connection = healthUrl.openConnection() as HttpURLConnection
    try {
        connection.useCaches = false
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.setRequestProperty("Cache-Control", "no-cache")
        if (connection.responseCode !in 200..299) throw IOException("Jev 서버 시각을 확인할 수 없습니다.")
        val serverTime = connection.date.takeIf { it > 0 }
            ?: throw IOException("Jev 서버 응답에 시각이 없습니다.")
        return copy(observedAt = serverTime)
    } finally {
        connection.disconnect()
    }
}
