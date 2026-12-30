import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.regex.Pattern

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.baselineprofile")
}

fun releaseSecret(propertyName: String, environmentName: String): String? =
    providers.gradleProperty(propertyName)
        .orElse(providers.environmentVariable(environmentName))
        .orNull

val releaseStoreFilePath = releaseSecret("sleepdown.releaseStoreFile", "SLEEPDOWN_RELEASE_STORE_FILE")
val releaseStorePassword = releaseSecret("sleepdown.releaseStorePassword", "SLEEPDOWN_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSecret("sleepdown.releaseKeyAlias", "SLEEPDOWN_RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSecret("sleepdown.releaseKeyPassword", "SLEEPDOWN_RELEASE_KEY_PASSWORD")
val remoteConfigSecret = releaseSecret("sleepdown.remoteConfigSecret", "SLEEPDOWN_REMOTE_CONFIG_SECRET").orEmpty()
val sleepDownVersionName = "2.1.5"
val skipReleaseResourceShrink = providers.gradleProperty("sleepdown.skipReleaseResourceShrink")
    .map(String::toBoolean)
    .getOrElse(false)
// Optional local adapter bundle for device testing. Release never includes this directory.
val eduAdapterTestAssets = providers.gradleProperty("sleepdown.eduAdapterTestAssets").orNull
val hasReleaseSigning = listOf(
    releaseStoreFilePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { !it.isNullOrBlank() }

@Suppress("UnstableApiUsage")
android {
    namespace = "com.xiaomanjun.sleepdownschedule"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildFeatures {
        buildConfig = true
        aidl = true
    }
    androidResources {
        // Match locales_config.xml (zh-CN + en) plus generic zh fallback so third-party
        // libraries' ~80 unsupported locales do not bloat resources.arsc (N15).
        localeFilters += listOf("zh-rCN", "zh", "en")
    }
    val testMaxParallelForks = providers.gradleProperty("sleepdown.testMaxParallelForks")
        .map { it.toIntOrNull()?.coerceIn(1, 4) ?: 1 }
        .getOrElse(1)
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "1536m"
            it.forkEvery = 20
            it.maxParallelForks = testMaxParallelForks
            // CI can point Robolectric at a Maven Central mirror; local runs keep the default download path.
            System.getenv("SLEEPDOWN_ROBOLECTRIC_REPO_URL")
                ?.takeIf { url -> url.isNotBlank() }
                ?.let { url -> it.systemProperty("robolectric.dependency.repo.url", url) }
        }
    }
    lint {
        disable += setOf(
            "NullSafeMutableLiveData",
            "RememberInComposition",
            "FrequentlyChangingValue",
            "AutoboxingStateCreation",
            "ObsoleteLintCustomCheck",
            "GradleDependency",
            "VectorPath",
            "NestedWeights",
            "UnusedResources",
            "IconLauncherShape",
            "IconLocation",
            "IconDuplicates",
            // API 37 is still used only for compilation; changing target behavior is a release decision.
            "OldTargetApi",
            // The benchmark variant must stay unshrunk so baseline-profile tooling can inspect it.
            "NotShrinkingResources"
        )
    }

    defaultConfig {
        applicationId = "com.xiaomanjun.sleepdownschedule"
        minSdk = 26
        targetSdk = 36
        versionCode = 49
        versionName = sleepDownVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SLEEPDOWN_API_BASE_URL", "\"https://api.sleepdownschedule.cn\"")
        buildConfigField("boolean", "SLEEPDOWN_SHARED_VIEW_KIT_TEST",
            providers.gradleProperty("sleepdown.sharedViewKitTest").map(String::toBoolean).getOrElse(true).toString())
        buildConfigField("boolean", "SLEEPDOWN_SHARED_VIEW_KIT_DISABLED_FOR_BUILD",
            providers.gradleProperty("sleepdown.disableSharedViewKit").map(String::toBoolean).getOrElse(false).toString())
    }

    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
        if (eduAdapterTestAssets != null) {
            getByName("debug").assets.srcDir(eduAdapterTestAssets)
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseStoreFilePath))
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        all {
            buildConfigField("boolean", "SLEEPDOWN_LOCAL_EDU_TEST", "false")
        }
        getByName("debug") {
            buildConfigField("boolean", "SLEEPDOWN_LOCAL_EDU_TEST", (eduAdapterTestAssets != null).toString())
            if (eduAdapterTestAssets != null) versionNameSuffix = "-edu-test"
            applicationIdSuffix = ".debug"
            buildConfigField("String", "SLEEPDOWN_REMOTE_CONFIG_SECRET", "\"\"")
            buildConfigField("boolean", "SLEEPDOWN_REMOTE_AI_ENABLED", "false")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = !skipReleaseResourceShrink
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
            buildConfigField("String", "SLEEPDOWN_REMOTE_CONFIG_SECRET", "\"$remoteConfigSecret\"")
            buildConfigField("boolean", "SLEEPDOWN_REMOTE_AI_ENABLED", remoteConfigSecret.isNotBlank().toString())
        }
        create("benchmark") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isDebuggable = false
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

androidComponents {
    onVariants(selector().withName(Pattern.compile("benchmarkRelease"))) { variant ->
        variant.applicationId.set("${variant.applicationId.get()}.benchmark")
    }
}

tasks.configureEach {
    val createsReleaseArtifact = name.matches(Regex("(assemble|bundle|package).*Release$"))
    if (createsReleaseArtifact) {
        doFirst {
            check(hasReleaseSigning) {
                "SleepDown release signing is missing. Configure sleepdown.releaseStoreFile, " +
                    "sleepdown.releaseStorePassword, sleepdown.releaseKeyAlias and " +
                    "sleepdown.releaseKeyPassword (or the matching SLEEPDOWN_RELEASE_* environment variables)."
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xcontext-parameters")
    }
}

ksp {
    arg("room.schemaLocation", file("$projectDir/schemas").path)
}

dependencies {
    implementation(project(":agent-runtime"))
    implementation(project(":schedule-domain"))
    implementation(project(":sleepdown-coui"))

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.ui:ui:1.13.0")
    implementation("androidx.compose.runtime:runtime-tracing:1.13.0")
    implementation("androidx.compose.ui:ui-tooling-preview:1.13.0")
    debugImplementation("androidx.compose.ui:ui-tooling:1.13.0")

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.core:core:1.19.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.javascriptengine:javascriptengine:1.1.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.metrics:metrics-performance:1.0.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("gsai.sdk:sharedview-kit:1.0.0.4")
    implementation(project(":sleepdown-backdrop"))
    implementation("io.github.kyant0:shapes:1.2.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("androidx.room:room-runtime:2.8.3")
    implementation("androidx.room:room-ktx:2.8.3")
    ksp("androidx.room:room-compiler:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.13.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.13.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.16.1")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.room:room-testing:2.8.3")
    baselineProfile(project(":benchmark"))
}
