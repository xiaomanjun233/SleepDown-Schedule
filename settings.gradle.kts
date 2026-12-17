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

val useLocalMiuixBuild = providers.gradleProperty("sleepdown.useLocalMiuix")
    .map(String::toBoolean)
    .getOrElse(true)
val localMiuixBuild = if (useLocalMiuixBuild) {
    providers.gradleProperty("sleepdown.miuixSourcePath").orNull
        ?.let(::file)
        ?.takeIf { it.isDirectory }
        ?: file("../miuix-reference").takeIf { it.isDirectory }
} else {
    null
}

if (useLocalMiuixBuild && localMiuixBuild == null) {
    throw GradleException(
        "SleepDown requires the patched Miuix 0.9.3 source build. " +
            "Follow the Miuix setup commands in README.md or set sleepdown.miuixSourcePath."
    )
}

if (localMiuixBuild != null) {
    includeBuild(localMiuixBuild) {
        dependencySubstitution {
            substitute(module("top.yukonga.miuix.kmp:miuix-ui-android")).using(project(":miuix-ui"))
            substitute(module("top.yukonga.miuix.kmp:miuix-preference-android")).using(project(":miuix-preference"))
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
            filter { includeGroup("gsai.sdk") }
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
include(":kyant-backdrop")
project(":kyant-backdrop").projectDir = file("third_party/kyant-backdrop")

