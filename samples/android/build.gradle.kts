import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

dependencies {
    // How a real app adds Tracewell: the full SDK in debug, an empty twin in release.
    debugImplementation(project(":tracewell-android"))
    releaseImplementation(project(":tracewell-android-noop"))
    debugImplementation(project(":tracewell-okhttp"))
    releaseImplementation(project(":tracewell-okhttp-noop"))
    implementation(libs.okhttp)

    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
}

private fun javaStringLiteral(value: String): String = buildString {
    append('"')
    for (character in value) {
        when {
            character == '"' || character == '\\' -> append('\\').append(character)
            character < ' ' || character == '\u007f' -> {
                append('\\').append(character.code.toString(8).padStart(3, '0'))
            }
            character > '~' -> append("\\u").append(character.code.toString(16).padStart(4, '0'))
            else -> append(character)
        }
    }
    append('"')
}

android {
    namespace = "io.github.dirajnaik20.tracewellsample"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.dirajnaik20.tracewellsample"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        debug {
            val localProperties = rootProject.file("local.properties")
            val properties = Properties()
            if (localProperties.isFile) {
                localProperties.inputStream().use { properties.load(it) }
            }
            val aiKey = properties.getProperty("TRACEWELL_AI_KEY", "")
            buildConfigField("String", "TRACEWELL_AI_KEY", javaStringLiteral(aiKey))
        }
        release {
            buildConfigField("String", "TRACEWELL_AI_KEY", javaStringLiteral(""))
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

/**
 * The rule that matters most for an SDK like this: a release build contains no Tracewell code except
 * the two empty classes (`Tracewell` and `TracewellInterceptor`) from the no-op artifacts. This reads every class name out of the built
 * APK and fails if anything else from Tracewell is in there.
 *
 * Run `./gradlew :samples:android:verifyReleaseHasNoTracewell`. Pass `-Ptracewell.checkVariant=debug`
 * to see it fail on the debug build, which proves the check can catch something.
 */
tasks.register("verifyReleaseHasNoTracewell") {
    // Everything the action needs is read here, because a task action may not touch the build script itself.
    val variant = (findProperty("tracewell.checkVariant") as String?) ?: "release"
    group = "verification"
    description = "Fails if the $variant APK contains Tracewell classes other than the no-op ones."
    dependsOn("assemble${variant.replaceFirstChar { it.uppercase() }}")

    val apkDir = layout.buildDirectory.dir("outputs/apk/$variant")
    doLast {
        val checkVariant = variant
        val apks = apkDir.get().asFile.walkTopDown().filter { it.extension == "apk" }.toList()
        check(apks.isNotEmpty()) { "No $checkVariant APK found in ${apkDir.get().asFile}" }

        // Class names sit in each dex file's string table as `Lpackage/Name;`.
        val typeName = Regex("Lio/github/dirajnaik20/tracewell/[A-Za-z0-9_$/]+;")
        val allowed = { name: String ->
            name == "Lio/github/dirajnaik20/tracewell/Tracewell;" ||
                name == "Lio/github/dirajnaik20/tracewell/okhttp/TracewellInterceptor;" ||
                name.startsWith("Lio/github/dirajnaik20/tracewell/noop/") ||
                name.startsWith("Lio/github/dirajnaik20/tracewell/okhttp/noop/")
        }
        val offenders = sortedSetOf<String>()
        ZipFile(apks.first()).use { zip ->
            zip.entries().asSequence().filter { it.name.endsWith(".dex") }.forEach { entry ->
                val text = String(zip.getInputStream(entry).readBytes(), Charsets.ISO_8859_1)
                typeName.findAll(text).map { it.value }.filterNot(allowed).forEach(offenders::add)
            }
        }
        if (offenders.isNotEmpty()) {
            throw GradleException(
                "The $checkVariant build contains ${offenders.size} Tracewell classes that should not be there:\n" +
                    offenders.take(15).joinToString("\n") { "  " + it.removePrefix("L").removeSuffix(";").replace('/', '.') } +
                    if (offenders.size > 15) "\n  ... and ${offenders.size - 15} more" else "",
            )
        }
        println("OK: ${apks.first().name} has no Tracewell classes except the no-op ones.")
    }
}
