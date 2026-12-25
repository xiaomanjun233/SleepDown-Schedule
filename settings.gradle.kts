pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.application") {
                useModule("com.android.tools.build:gradle:${requested.version}")
            }
        }
    }
    repositories {
        providers.gradleProperty("sleepdown.localMavenPath").orNull
            ?.let(::file)
            ?.takeIf { it.isDirectory }
            ?.let { localRepository -> maven { url = localRepository.toURI() } }
        mavenLocal()
        val useMirrors = providers.gradleProperty("sleepdown.useMavenMirrors").map(String::toBoolean).getOrElse(true)
        if (useMirrors) maven { url = uri("https://maven.aliyun.com/repository/google") }
        google()
        mavenCentral()
        gradlePluginPortal()
        if (useMirrors) {
            maven { url = uri("https://maven.aliyun.com/repository/central") }
            maven { url = uri("https://maven.aliyun.com/repository/gradle-plugin") }
        }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        exclusiveContent {
            forRepository {
                maven {
                    name = "ITGSASharedViewKit"
                    url = uri("http://nexus.itgsa.com:5566/repository/sharedViewKit/")
                    isAllowInsecureProtocol = true
                }
            }
            filter { includeVersion("gsai.sdk", "sharedview-kit", "1.0.0.4") }
        }
        providers.gradleProperty("sleepdown.localMavenPath").orNull
            ?.let(::file)
            ?.takeIf { it.isDirectory }
            ?.let { localRepository -> maven { url = localRepository.toURI() } }
        mavenLocal()
        val useMirrors = providers.gradleProperty("sleepdown.useMavenMirrors").map(String::toBoolean).getOrElse(true)
        if (useMirrors) maven { url = uri("https://maven.aliyun.com/repository/google") }
        google()
        mavenCentral()
        if (useMirrors) {
            maven { url = uri("https://maven.aliyun.com/repository/central") }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }
    }
}

rootProject.name = "CourseSchedule"
include(":app")
include(":agent-runtime")
include(":schedule-domain")
include(":sleepdown-coui")
project(":sleepdown-coui").projectDir = file("third_party/coui-kit")
include(":benchmark")
include(":coloros-wakeup-proxy")
include(":sleepdown-backdrop")

