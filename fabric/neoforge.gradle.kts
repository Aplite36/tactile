import java.time.Duration

// The NeoForge side of build.gradle.kts, for the versions that end in -neoforge.
plugins {
    id("net.neoforged.moddev")
}

// The table of the Minecraft version counts here too, not only the one with -neoforge in its name
sc.properties.tags(sc.current.version)

version = "${sc.properties["mod.version"]}+${sc.current.project}"
base.archivesName = sc.properties["mod.id"]

val requiredJava: JavaVersion = if (sc.current.parsed >= "26.1") JavaVersion.VERSION_25 else JavaVersion.VERSION_21

repositories { mavenCentral() }

val gametest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

neoForge {
    version = sc.properties["deps.neoforge"]
    addModdingDependenciesTo(gametest)

    val tactile by mods.registering { sourceSet(sourceSets.main.get()) }
    val tests by mods.registering { sourceSet(gametest) }

    runs {
        register("client") {
            client()
            gameDirectory = rootProject.file("run/${sc.current.project}")
            loadedMods = listOf(tactile.get())
        }
        // The same in-game tests as on Fabric, in a folder that is emptied before each run
        register("clientGameTest") {
            client()
            sourceSet = gametest
            gameDirectory = layout.buildDirectory.dir("run/clientGameTest")
            loadedMods = listOf(tactile.get(), tests.get())
        }
    }
}

dependencies {
    // Only for its annotations, which newer versions of Minecraft bring along
    if (sc.current.parsed < "1.21.11") compileOnly("org.jspecify:jspecify:1.0.0")

    // core and hid4java ship inside the mod jar. JNA comes from Minecraft itself.
    implementation(project(":core")) { exclude(group = "net.java.dev.jna") }
    jarJar(project(":core")) { isTransitive = false }
    jarJar("org.hid4java:hid4java:0.8.0") { isTransitive = false }
    // Before 1.21.9 a run from Gradle only sees plain libraries that are listed here
    if (sc.current.parsed < "1.21.9") "additionalRuntimeClasspath"(project(":core"))
    "gametestImplementation"(project(":core")) { exclude(group = "net.java.dev.jna") }
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava
    toolchain { languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion) }
}

apply(from = rootProject.file("fabric/resources.gradle.kts"))

tasks {
    named<JavaExec>("runClientGameTest") {
        val folder = layout.buildDirectory.dir("run/clientGameTest").get().asFile
        timeout = Duration.ofMinutes(30)
        doFirst {
            folder.deleteRecursively()
            folder.mkdirs()
        }
        // A game that closes before the tests start would look like a pass
        doLast {
            val passed = folder.resolve("checks-passed.txt").takeIf { it.exists() }?.readText()?.toInt() ?: 0
            if (passed == 0) throw GradleException("No in-game check ran")
            println("$passed in-game checks passed")
        }
    }
}
