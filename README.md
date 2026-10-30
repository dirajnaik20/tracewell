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
* [/samples/android](./samples/android) is a small host app that uses both, and checks the release build.

### Using it in an Android app

```kotlin
debugImplementation(project(":tracewell-android"))
releaseImplementation(project(":tracewell-android-noop"))
```

No code is needed: Tracewell finds the app's database and adds a launcher shortcut. `Tracewell.open(context)` opens it
from code, and `Tracewell.install(context, databaseName = "app.db")` picks a specific database.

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