plugins {
    id("com.android.library")
    id("kotlin-android")
    id("kotlin-kapt")
    id("kotlinx-serialization")
    id("kotlin-parcelize")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs +=
            listOf(
                "-Xcontext-receivers",
            )
    }
    namespace = "com.swordfish.touchinput.controller"

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = deps.versions.kotlinExtension
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(project(":retrograde-util"))

    implementation(platform(deps.libs.androidx.compose.composeBom))
    implementation(deps.libs.androidx.compose.geometry)
    implementation(deps.libs.androidx.compose.runtime)
    implementation(deps.libs.androidx.compose.ui)
    implementation(deps.libs.androidx.compose.material3)

    implementation(deps.libs.androidx.appcompat.constraintLayout)
    implementation(deps.libs.androidx.appcompat.appcompat)
    implementation(deps.libs.androidx.lifecycle.commonJava8)
    implementation(deps.libs.material)
    implementation(deps.libs.androidx.preferences.preferencesKtx)
    implementation(deps.libs.flowPreferences)
    implementation(deps.libs.kotlin.serialization)
    implementation(deps.libs.kotlin.serializationJson)

    implementation(kotlin(deps.libs.kotlin.stdlib))

    kapt(deps.libs.androidx.lifecycle.processor)
}

// TEMP diagnostic: surface Kotlin compiler errors as CI annotations
// (daemon output bypasses the root TEMP-DIAG log listener). Revert
// before merge once the compile error is fixed.
val printKotlinDaemonLog by tasks.registering {
    doLast {
        val daemonDir = File(System.getProperty("user.home"), ".kotlin/daemon")
        daemonDir
            .listFiles()
            ?.sortedByDescending { it.lastModified() }
            ?.take(3)
            ?.forEach { logFile ->
                logFile
                    .readLines()
                    .filter { it.contains("e: ") || it.contains("error:") }
                    .takeLast(60)
                    .forEach { line -> println("::error::TEMP-DIAG " + line.take(600)) }
            }
    }
}

tasks.named("compileDebugKotlin") {
    finalizedBy(printKotlinDaemonLog)
}
