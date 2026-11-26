This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/sdk](./sdk/src) holds the screens and the data engine, written once for every platform.
  - [commonMain](./sdk/src/commonMain/kotlin) is the shared code: theme, screens, database reading, change detection, log and crash logic.
  - [androidMain](./sdk/src/androidMain/kotlin) and [iosMain](./sdk/src/iosMain/kotlin) hold what differs per platform, such as log capture and the crash hook.

* [/tracewell-android](./tracewell-android) is the Android SDK that host apps add as `debugImplementation`.
  It starts itself, adds a "Tracewell" launcher shortcut, and opens Tracewell in its own task.
* [/tracewell-android-noop](./tracewell-android-noop) has the same public API with empty bodies, for `releaseImplementation`,
  so a release build contains no Tracewell code.
* [/tracewell-okhttp](./tracewell-okhttp) is an OkHttp interceptor that records the app's API calls for the Network tab, and
  [/tracewell-okhttp-noop](./tracewell-okhttp-noop) is its empty twin for builds without Tracewell.
* [/samples/android](./samples/android) is a small host app that uses all of them, and checks the release build.

### Using it in an Android app

```kotlin
debugImplementation(project(":tracewell-android"))
releaseImplementation(project(":tracewell-android-noop"))
```

No code is needed: Tracewell finds the app's database and adds a launcher shortcut. `Tracewell.open(context)` opens it
from code, and `Tracewell.install(context, databaseName = "app.db")` picks a specific database.

### Seeing API calls (the Network tab)

The Network tab needs one line, because OkHttp has no global hook. Add the interceptor where the app builds its
`OkHttpClient`, in debug builds only, before any interceptor that encrypts or compresses bodies:

```kotlin
debugImplementation("dev.tracewell:tracewell-okhttp:0.1.0")
releaseImplementation("dev.tracewell:tracewell-okhttp-noop:0.1.0")   // and the same for every other non-debug build type

OkHttpClient.Builder()
    .apply { TracewellInterceptor().takeIf { BuildConfig.DEBUG }?.let { addInterceptor(it) } }
```

It records method, URL, headers, bodies (up to 1 MB as text; longer ones are cut and marked), status, timing and size, and never changes a request or
a response. Until it is added, the Network tab shows the code to paste.

### Explaining crashes and errors with AI

Create a key under **API Keys** in Groq Console and add it to the project's `local.properties`. [Groq Console](https://console.groq.com/keys)

```properties
TRACEWELL_AI_KEY=gsk_...
```

The sample picks it up on the next debug build. In your own app, expose it through a debug-only
`BuildConfig` field and call `Tracewell.install(context, aiKey = BuildConfig.TRACEWELL_AI_KEY)`.
The key is built into debug APKs, so only share those builds with people who should have access to the key.

When you ask for an explanation, Tracewell sends the crash and stack trace or the selected error
log line, plus up to 50 preceding log lines, to Groq. It masks recognizable tokens, API keys,
email addresses and passwords first. The default model is `openai/gpt-oss-120b`. Pass
`aiModel = "openai/gpt-oss-20b"` to `Tracewell.install` to choose a different model.

### Seeing API calls in a notification

Tracewell can show a silent notification with the call count, failures, up to five recent calls
and any saved crash. On Android 13 and newer, choose **Turn on** in the Network tab to grant
notification permission. Call `Tracewell.install(context, showNotification = false)` to turn it off.

### Using it in another app on this machine

Publish to your local Maven folder (`~/.m2`) once, and again after any change to Tracewell:

```
./gradlew publishToMavenLocal
```

Then, in the other app, allow local Maven in `settings.gradle` (inside `dependencyResolutionManagement { repositories { ... } }`):

```
mavenLocal()
```

and add the two lines to `app/build.gradle`:

```
debugImplementation("dev.tracewell:tracewell-android:0.1.0")
releaseImplementation("dev.tracewell:tracewell-android-noop:0.1.0")   // optional: only needed if code calls Tracewell
```

The group name `dev.tracewell` and the version are placeholders; both live in [gradle.properties](./gradle.properties).

What the other app needs to match:
- **compileSdk 35 or newer, and minSdk 24 or newer.** The SDK is pinned to Compose Multiplatform 1.8.2 (Compose 1.8), AndroidX activity 1.10, core 1.16 and lifecycle 2.9, which all fit `compileSdk 35`. The no-op artifact has no `compileSdk` requirement.
- **Android Gradle Plugin 8.10 or newer.** Tested with AGP 8.10.1 on Gradle 8.11.1.
- **Kotlin 2.0 or newer** if the app calls `Tracewell` from Kotlin: the public classes are written with Kotlin 2.0 metadata. The rest of the SDK is built with Kotlin 2.2 but is only read at run time.
- **Compose is upgraded to 1.8.x** in debug builds if the app uses an older version, because Gradle picks the highest.
- Tracewell starts from its own `ContentProvider`, not AndroidX Startup, so apps that remove Startup's provider from their manifest still work with no extra code.
- With several databases, Tracewell shows the largest one that is not made by a well-known library (WorkManager, Firebase, Chucker and similar). Call `Tracewell.install(context, databaseName = "yourdb")` to pick a specific one.
- Tracewell reads the database read-only, so a database encrypted with SQLCipher in that build cannot be opened.

The versions behind these requirements are in [gradle/libs.versions.toml](./gradle/libs.versions.toml). To see why a library
version was chosen, look for `minCompileSdk` in its `aar-metadata.properties`.

### Running the apps

- Android sample app: `./gradlew :samples:android:installDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Running tests

- Shared logic and SDK on the JVM: `./gradlew :sdk:testAndroidHostTest :tracewell-android:testDebugUnitTest`
- On a connected Android device (real SQLite and logcat): `./gradlew :sdk:connectedAndroidDeviceTest`
- Release build contains no Tracewell code: `./gradlew :samples:android:verifyReleaseHasNoTracewell`
- iOS tests: `./gradlew :sdk:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
