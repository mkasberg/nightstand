@file:OptIn(okhttp3.internal.OkHttpInternalApi::class)

package com.mkasberg.nightstand.testing

import okhttp3.OkHttpClient
import okhttp3.internal.platform.Platform
import java.util.concurrent.TimeUnit

/**
 * OkHttp client for JVM unit tests. On the unit-test classpath OkHttp picks its Android platform
 * (Paparazzi ships real framework classes) which cannot initialise, so reset to the generic platform.
 */
fun testHttpClient(timeoutSeconds: Long = 2): OkHttpClient {
    Platform.resetForTests(Platform())
    return OkHttpClient.Builder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()
}
