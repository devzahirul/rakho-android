pluginManagement {
    repositories {
        google()
        // Google's mirror of Maven Central first: GitHub runners share IPs that Maven Central
        // rate-limits (HTTP 429). Same artifacts; Maven Central stays the fallback (issue #50).
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central first: GitHub runners share IPs that Maven Central
        // rate-limits (HTTP 429). Same artifacts; Maven Central stays the fallback (issue #50).
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
        mavenCentral()
        // Only sherpa-onnx, which its makers publish nowhere else (issue #42).
        exclusiveContent {
            forRepository { maven("https://jitpack.io") { name = "JitPack" } }
            filter { includeGroup("com.github.k2-fsa.sherpa-onnx") }
        }
    }
}

rootProject.name = "rakho"
include(":domain", ":data", ":media", ":app")
