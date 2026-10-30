import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    alias(libs.plugins.androidLibrary)
    `maven-publish`
    alias(libs.plugins.composeCompiler)
}

kotlin {
    // These two modules are on the host app's compile classpath, so the Kotlin library they declare must be one a
    // Kotlin 2.0 compiler can read. Without this the host would be pushed onto the stdlib this repo builds with.
    coreLibrariesVersion = "2.0.21"
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
        // Apps still on Kotlin 2.0 must be able to read the public `Tracewell` class, and a compiler can only
        // read metadata up to one version newer than itself. Writing it at the 2.0 language level keeps it readable.
        languageVersion = KotlinVersion.KOTLIN_2_0
        apiVersion = KotlinVersion.KOTLIN_2_0
    }
}

android {
    namespace = "io.github.dirajnaik20.tracewell.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    publishing {
        singleVariant("release") { withSourcesJar() }
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":sdk"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.sqlite.framework)
    implementation(libs.androidx.startup.runtime)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.testJunit)
    testImplementation(libs.junit)
}

// What `publishToMavenLocal` puts in ~/.m2 for other apps on this machine.
publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = project.name
            afterEvaluate { from(components["release"]) }
        }
    }
}
