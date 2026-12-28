plugins {
    id("com.android.kotlin.multiplatform.library") version "9.2.1" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.3.10" apply false
    id("com.android.application") version "9.2.1" apply false
    id("com.android.library") version "9.2.1" apply false
    id("com.android.test") version "9.2.1" apply false
    id("org.jetbrains.kotlin.android") version "2.3.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.10" apply false
    id("com.google.devtools.ksp") version "2.3.4" apply false
    id("androidx.baselineprofile") version "1.5.0-alpha07" apply false
}

tasks.register("ciVerify") {
    group = "verification"
    description = "Compile release and device tests and run all JVM suites."
    dependsOn(
        ":app:compileReleaseKotlin",
        ":agent-runtime:test", ":schedule-domain:test",
        ":sleepdown-backdrop:testAndroidHostTest", ":coloros-wakeup-proxy:testDebugUnitTest",
        ":app:testDebugUnitTest", ":app:compileDebugAndroidTestKotlin"
    )
}

tasks.register("ciCheck") {
    group = "verification"
    description = "Run ciVerify and assemble the debug APK."
    dependsOn(":ciVerify", ":app:assembleDebug")
}
