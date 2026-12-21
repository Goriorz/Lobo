// Lobo Desktop JVM backend: bridges Lobo's shared pure-JVM modules (:api-spotify, :host-cdp,
// :jam, :band) + automatic official artist/album logo engine to the Electron desktop shell on
// Windows and macOS.
// GPL-3.0 (see LICENSE at repository root).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("app.lobo.desktop.LoboDesktopServerKt")
}

dependencies {
    implementation(project(":api"))
    implementation(project(":api-spotify"))
    implementation(project(":host-cdp"))
    implementation(project(":jam"))
    implementation(project(":band"))
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.core)
    implementation("org.json:json:20240303")

    testImplementation("junit:junit:4.13.2")
    testImplementation(libs.coroutines.test)
}

tasks.register<Jar>("fatJar") {
    group = "build"
    description = "Assembles a standalone executable JAR for Lobo Desktop."
    archiveFileName.set("lobo-desktop-server.jar")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "app.lobo.desktop.LoboDesktopServerKt"
    }
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.endsWith(".jar") }
            .map { zipTree(it) }
    })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
}
