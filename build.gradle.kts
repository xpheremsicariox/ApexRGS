import com.android.build.gradle.BaseExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath(deps.plugins.android)
        classpath(deps.plugins.navigationSafeArgs)
        classpath(deps.plugins.kotlinGradlePlugin)
    }
}

plugins {
    id("org.jetbrains.kotlin.jvm") version deps.versions.kotlin
    id("com.github.ben-manes.versions") version "0.51.0"
    id("org.jetbrains.kotlin.plugin.serialization") version "1.4.0"
    id("org.jlleitschuh.gradle.ktlint") version "12.1.0"
    id("com.android.test") version "8.7.1" apply false
    id("org.jetbrains.kotlin.android") version deps.versions.kotlin apply false
    id("androidx.baselineprofile") version "1.2.4" apply false
    id("com.android.application") version "8.7.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version deps.versions.kotlin apply false
}

allprojects {
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        maven { setUrl("https://jitpack.io") }
    }

    configurations.all {
        resolutionStrategy.eachDependency {
            when (requested.group) {
                "com.google.android.gms" -> useVersion(deps.versions.gms)
                "org.jetbrains.kotlin" -> {
                    if (requested.name.startsWith("kotlin-stdlib-jre")) {
                        with(requested) {
                            useTarget("$group:${name.replace("jre", "jdk")}:$version")
                        }
                    }
                    useVersion(deps.versions.kotlin)
                }
            }
        }
    }
}

subprojects {
    afterEvaluate {
        if (hasProperty("android")) {
            // BaseExtension is common parent for application, library and test modules
            apply(plugin = "org.jlleitschuh.gradle.ktlint")

            extensions.configure(BaseExtension::class.java) {
                compileSdkVersion(deps.android.compileSdkVersion)
                buildToolsVersion(deps.android.buildToolsVersion)
                defaultConfig {
                    minSdkVersion(deps.android.minSdkVersion)
                    targetSdkVersion(deps.android.targetSdkVersion)
                    multiDexEnabled = true
                }
                lintOptions {
                    isAbortOnError = true
                    disable("UnusedResources") // https://issuetracker.google.com/issues/63150366
                    disable("InvalidPackage")
                    disable("VectorPath")
                    disable("TrustAllX509TrustManager")
                }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
            }
        }
    }

    configurations {
        all {
            exclude(group = "com.google.code.findbugs", module = "jsr305")
        }
    }
}

tasks {
    "clean"(Delete::class) {
        delete(buildDir)
    }
}

// Temporary diagnostic: surface unit-test failures as CI annotations.
subprojects {
    val testReportDiagnostic =
        tasks.register("testReportDiagnostic") {
            val resultsDir = layout.buildDirectory.dir("test-results")
            inputs.dir(resultsDir).optional(true)
            doLast {
                val dir = inputs.files.singleFile
                val reports =
                    if (dir.exists()) {
                        dir
                            .walkTopDown()
                            .filter { it.name.startsWith("TEST-") && it.extension == "xml" }
                            .toList()
                    } else {
                        emptyList()
                    }
                println("::warning title=Test diagnostic::reports=${reports.size} dir=$dir")
                reports.forEach { report ->
                    val text = report.readText()
                    if (text.contains("<failure") || text.contains("<error")) {
                        val summary = text.replace("\n", " | ").take(1400)
                        println("::error title=Test report ${report.name}::$summary")
                    }
                }
            }
        }
    tasks.withType<Test>().configureEach {
        finalizedBy(testReportDiagnostic)
        testLogging {
            exceptionFormat = TestExceptionFormat.FULL
            showExceptions = true
            showCauses = true
            showStackTraces = true
        }
        addTestListener(
            object : TestListener {
                override fun beforeSuite(suite: TestDescriptor) = Unit

                override fun afterSuite(
                    suite: TestDescriptor,
                    result: TestResult,
                ) = Unit

                override fun beforeTest(testDescriptor: TestDescriptor) = Unit

                override fun afterTest(
                    testDescriptor: TestDescriptor,
                    result: TestResult,
                ) {
                    if (result.resultType == TestResult.ResultType.FAILURE) {
                        val message =
                            result.exception
                                ?.toString()
                                ?.replace("\n", " | ")
                                ?.take(900)
                        println(
                            "::error title=Unit test failure::" +
                                "${testDescriptor.className}.${testDescriptor.name} $message",
                        )
                    }
                }
            },
        )
    }
}
