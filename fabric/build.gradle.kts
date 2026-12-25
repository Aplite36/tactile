plugins {
    // Applies the right Loom variant for each Minecraft version
    id("dev.kikugie.loom-back-compat")
}

version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = sc.properties["mod.id"]

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
        filter { includeGroup("maven.modrinth") }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${sc.current.version}")
    loomx.applyMojangMappings()
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")

    // Only for its annotations, which newer versions of Minecraft bring along
    if (sc.current.parsed < "1.21.11") compileOnly("org.jspecify:jspecify:1.0.0")

    // Only for the settings button in Mod Menu. -Pmodmenu also puts it in the game, for the in-game tests.
    val modmenu = "maven.modrinth:modmenu:${sc.properties["deps.modmenu"]}"
    modCompileOnly(modmenu)
    if (providers.gradleProperty("modmenu").isPresent) modRuntimeOnly(modmenu)

    // core and hid4java ship inside the mod jar. JNA comes from Minecraft itself.
    implementation(project(":core"))
    include(project(":core"))
    include("org.hid4java:hid4java:0.8.0")
}

fabricApi {
    // In-game tests: ./dev gametest [version] creates a world and drives the
    // mod with a simulated controller. Sources live in fabric/src/gametest.
    configureTests {
        createSourceSet = true
        modId = "tactile-gametest"
        enableGameTests = false
        enableClientGameTests = true
        eula = true
    }
}

loom {
    runConfigs.all { preferGradleTask = true }
    // ./dev run keeps its worlds and options here. Versions before 26.4 get a folder each, because
    // an older game can damage a world that a newer one has saved.
    // The in-game tests use their own folder, which Loom wipes before each run.
    runConfigs.named("client") { runDirectory = rootProject.file(if (sc.current.parsed >= "26.4") "run" else "run/${sc.current.version}") }
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava
    toolchain { languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion) }
}

apply(from = rootProject.file("fabric/resources.gradle.kts"))

tasks {
    // Without a graphics driver the game closes before any test and still exits with 0.
    named("runClientGameTest") {
        val log = layout.buildDirectory.file("run/clientGameTest/logs/latest.log").get().asFile
        doLast {
            check(log.isFile && log.readText().contains("[tactile-gametest] ok:")) {
                "The in-game tests never ran. The reason is in $log"
            }
        }
    }
}
