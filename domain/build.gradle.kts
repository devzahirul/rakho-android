// Pure Kotlin editing and export-planning rules. No Android dependency is allowed here,
// so the timeline, section and job logic run as fast JVM tests on every pull request.
plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

// The domain holds every editing and recovery rule, so CI requires every line to be executed
// by a test. Branch coverage is a ratchet at the measured level: most remaining branches are
// compiler-generated equals/hashCode/copy code of data classes, which Kover cannot exclude.
// Raise the branch bound whenever it improves; never lower it.
kover {
    reports {
        filters {
            excludes {
                classes("*\$\$serializer", "*\$Companion")
            }
        }
        verify {
            rule("domain is fully covered") {
                bound { minValue = 100; coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.LINE }
                // 64: removing unreachable piece-merging code (sections no longer cross cuts) took covered branches with it.
                bound { minValue = 64; coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH }
            }
        }
    }
}
