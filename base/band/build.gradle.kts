// Lobo Band: sample-accurate metronome synthesis, offline 4-stem DSP separation,
// WAV mixdown/export, and multi-device Band Sync protocol (LAN + NTP clock sync).
// Plain JVM module shared across Android and unit tests.
// GPL-3.0 (see LICENSE at repository root).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coroutines.core)
    testImplementation("junit:junit:4.13.2")
    testImplementation(libs.coroutines.test)
}
