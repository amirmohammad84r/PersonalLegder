rootProject.name = "PersonalLedger"

pluginManagement {
    repositories {
        // Offline fallback when dl.google.com is unreachable (common transient 404/block).
        maven {
            url = uri(rootDir.resolve("tools/local-maven"))
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        maven {
            url = uri(rootDir.resolve("tools/local-maven"))
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":androidApp")
include(":shared")