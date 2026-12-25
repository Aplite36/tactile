pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
        maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
    // Picks the right Loom flavour per Minecraft version (remapping before 26.1, none after)
    id("dev.kikugie.loom-back-compat") version "0.4.3"
    id("net.neoforged.moddev") version "2.0.151" apply false
    // Lets Gradle download the JDK each project needs
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "tactile"

// Plain Java library: device I/O, decoding, input maths. Never imports Minecraft.
include("core")

// The Minecraft layer, built once per supported version by Stonecutter.
include("fabric")
stonecutter {
    create(":fabric") {
        versions("26.4.1", "26.4", "26.3", "26.2", "26.1.2", "1.21.11", "1.21.1")
        // NeoForge builds of the same sources. To add one, list its Minecraft version here and give it
        // a table in fabric/stonecutter.properties.toml.
        for (mc in listOf("1.21.1")) version("$mc-neoforge", mc).buildscript("neoforge.gradle.kts")
        vcsVersion = "26.4"
    }
}
