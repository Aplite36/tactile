// Shared settings live in each subproject; the root project only lists what they build.

// Every mod jar Stonecutter builds, for tools/release/release.py. A new Minecraft version or loader
// shows up here once it is in settings.gradle.kts.
val releaseTargets by tasks.registering {
    group = "publishing"
    description = "Writes build/release-targets.json: each Minecraft version and loader a release builds."
}
gradle.projectsEvaluated {
    val targets = groovy.json.JsonOutput.toJson(subprojects
        .filter { it.parent?.file("stonecutter.gradle.kts")?.exists() == true }
        .sortedBy { it.path }
        .map { p ->
            val gameTest = if ("runClientGameTest" in p.tasks.names) "${p.path}:runClientGameTest" else ""
            val dir = p.projectDir.relativeTo(rootDir).invariantSeparatorsPath
            mapOf("name" to p.path.trim(':').replace(':', '-'), "path" to p.path, "dir" to dir,
                "node" to p.name, "gameTest" to gameTest)
        })
    val out = layout.buildDirectory.file("release-targets.json").get().asFile
    releaseTargets {
        inputs.property("targets", targets)
        outputs.file(out)
        doLast { out.writeText(targets + "\n") }
    }
}
