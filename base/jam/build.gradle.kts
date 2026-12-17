// Lobo Jam: hybrid Online WebSocket + LAN listen-together protocol, room state machine,
// clock/drift sync, and transports. Plain JVM module shared across Android and tests.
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
