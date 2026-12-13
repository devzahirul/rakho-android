// Room persistence for drafts, revisions, sources and export jobs.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.kover)
}

android {
    namespace = "app.rakho.data"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    // MigrationTestHelper reads exported schemas as test assets.
    sourceSets.getByName("test").assets.directories += "$projectDir/schemas"
    lint {
        warningsAsErrors = true
        abortOnError = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

room {
    // Exported schemas are reviewed in pull requests and drive the migration tests.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":domain"))
    api(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.sqlite.bundled)
    implementation(libs.kotlinx.coroutines.core)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric) {
        // Robolectric's native SQLite/graphics runtime is not used: Room runs on the bundled
        // SQLite driver and Media3 is pure Java. Excluding it avoids a very large download.
        exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.room.testing)
    testImplementation(libs.sqlite.bundled.jvm)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Room generates *_Impl classes; coverage measures the code written here.
kover {
    reports {
        filters {
            excludes {
                classes("*_Impl", "*_Impl\$*", "*_AutoMigration*")
            }
        }
        verify {
            // Ratchet at the measured JVM coverage. Code that only runs on a device (codecs,
            // Transformer, services, UI) is exercised by the instrumented and end-to-end jobs.
            // Raise these numbers whenever coverage improves; never lower them.
            rule("data coverage does not regress") {
                bound { minValue = 80; coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.LINE }
                bound { minValue = 60; coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH }
            }
        }
    }
}
