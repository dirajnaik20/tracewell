import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.mavenPublish)
}

kotlin {
    // Android's build forces an app's compile classpath to the versions its run-time classpath resolves to. If this
    // module declared the Kotlin library this repo builds with (2.2), an app on Kotlin 2.0 would be pushed onto a
    // library it cannot read. Declaring the oldest supported one lets the libraries below (2.1) set the ceiling.
    coreLibrariesVersion = "2.0.21"
    // iOS only shows sample data so far, so it is built only when asked for and never published: Xcode's build
    // sets SDK_NAME, and `-Ptracewell.ios=true` turns it on from the command line.
    val buildIos = providers.gradleProperty("tracewell.ios").map(String::toBoolean)
        .orElse(providers.environmentVariable("SDK_NAME").map { true })
        .getOrElse(false)
    if (buildIos) {
        listOf(
            iosArm64(),
            iosSimulatorArm64()
        ).forEach { iosTarget ->
            iosTarget.binaries.framework {
                baseName = "Shared"
                isStatic = true
            }
        }
    }
    android {
       namespace = "io.github.dirajnaik20.tracewell.sdk"
       compileSdk = libs.versions.android.compileSdk.get().toInt()
       minSdk = libs.versions.android.minSdk.get().toInt()
       compilerOptions {
           jvmTarget = JvmTarget.JVM_11
       }
       androidResources {
           enable = true
       }
       withHostTest {
           isIncludeAndroidResources = true
       }
       withDeviceTestBuilder {
           sourceSetTreeName = "test"
       }.configure {
           instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
       }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            api(libs.androidx.sqlite)
            api(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
            implementation(libs.androidx.sqlite.framework)
        }
    }
}
