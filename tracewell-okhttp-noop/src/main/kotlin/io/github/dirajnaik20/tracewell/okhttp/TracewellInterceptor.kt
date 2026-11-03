package io.github.dirajnaik20.tracewell.okhttp

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Same public API as the real interceptor, and does nothing: every call passes straight through. Use it in builds
 * that do not include Tracewell, so the line that adds the interceptor still compiles. Keep this in step with the real one.
 */
@Suppress("UNUSED_PARAMETER")
class TracewellInterceptor @JvmOverloads constructor(maxBodyBytes: Long = 1024 * 1024) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}
