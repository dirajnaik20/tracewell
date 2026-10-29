package io.github.dirajnaik20.tracewell

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform