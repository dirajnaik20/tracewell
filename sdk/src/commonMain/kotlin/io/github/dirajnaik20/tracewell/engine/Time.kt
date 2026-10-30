package io.github.dirajnaik20.tracewell.engine

/** Milliseconds since 1970. Per platform because `kotlin.time.Clock` is not stable in the older Kotlin versions we support. */
expect fun currentTimeMillis(): Long
