plugins {
    `java-library`
}

group = "io.github.aplite36.tactile"
version = "0.1.0"
base.archivesName = "tactile-core"

repositories { mavenCentral() }

dependencies {
    // hid4java bundles hidapi for every desktop OS and runs on JNA.
    api("org.hid4java:hid4java:0.8.0") { exclude(group = "net.java.dev.jna") }
    // Minecraft ships its own JNA (5.19.x). The mod uses that copy; core only needs it to compile and test.
    compileOnlyApi("net.java.dev.jna:jna:5.17.0")
    testImplementation("net.java.dev.jna:jna:5.17.0")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Compiled for Java 17, which covers every Minecraft version worth porting to (1.20.1 and later).
tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
    // Tests read the recorded controller packets in /fixtures
    systemProperty("tactile.fixtures", rootProject.file("fixtures").absolutePath)
}

// A runnable jar for checking the library on real hardware, outside Minecraft: ./dev probe
val probeRuntime by configurations.creating
dependencies { probeRuntime("net.java.dev.jna:jna:5.17.0") }

interface ArchiveAccess {
    @get:Inject val archives: ArchiveOperations
}

tasks.register<Jar>("probeJar") {
    val archives = objects.newInstance<ArchiveAccess>().archives
    val libs = configurations.runtimeClasspath.get().incoming.files + probeRuntime.incoming.files
    group = "verification"
    description = "Builds tactile-probe.jar, which connects to the controller and shows live input."
    archiveFileName = "tactile-probe.jar"
    manifest { attributes("Main-Class" to "io.github.aplite36.tactile.core.probe.ProbeMain", "Enable-Native-Access" to "ALL-UNNAMED") }
    from(sourceSets.main.get().output)
    from(libs.elements.map { files -> files.map { archives.zipTree(it) } })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "module-info.class")
}
