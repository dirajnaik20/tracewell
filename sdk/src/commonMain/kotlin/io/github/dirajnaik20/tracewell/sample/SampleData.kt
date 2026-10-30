package io.github.dirajnaik20.tracewell.sample

import io.github.dirajnaik20.tracewell.core.CrashRecord

/** Placeholder content that mirrors the Figma frames, until real log capture replaces it. */
object SampleData {
    val crash = CrashRecord(
        timeMillis = 0L,
        exceptionType = "java.lang.NullPointerException",
        message = "Attempt to invoke virtual method on a null object reference",
        location = "ProfileView.kt:142 in renderAvatar",
        stackTrace = listOf(
            "java.lang.NullPointerException: userProfile",
            "    at ProfileView.renderAvatar(ProfileView.kt:142)",
            "    at ProfileView.onDraw(ProfileView.kt:96)",
            "    at android.view.View.draw(View.java:21420)",
        ),
    )
}
