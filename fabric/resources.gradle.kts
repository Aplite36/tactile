import dev.kikugie.stonecutter.build.StonecutterBuildExtension

// What both mod loaders need: the right sources, the mod's description and its list of mixins.
val sc = the<StonecutterBuildExtension>()
val neoforge = sc.current.project.endsWith("-neoforge")
val java = the<JavaPluginExtension>().targetCompatibility.majorVersion

// Each loader leaves out the other one's classes
the<SourceSetContainer>().configureEach {
    if (neoforge) java.exclude("**/loader/FabricStart.java", "**/loader/ModMenuButton.java", "**/test/TestModKeys.java", "**/test/old/FabricRunner.java")
    else java.exclude("**/neoforge/**")
}

val minecraft = if (neoforge) mapOf(
    "minecraft" to sc.current.version,
    "neoforge" to sc.properties["mod.neoforge_compat"],
) else mapOf(
    "minecraft" to sc.properties["mod.mc_compat"],
    "loader" to Regex("\\d+\\.\\d+").find(sc.properties["deps.fabric_loader"])!!.value,
    "fabric_api" to sc.properties["deps.fabric_api_min"],
)

tasks.named<ProcessResources>("processResources") {
    val props = mapOf(
        "id" to sc.properties["mod.id"],
        "name" to sc.properties["mod.name"],
        "version" to sc.properties["mod.version"],
        "java" to java,
    ) + minecraft
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml")) { expand(props) }
    if (neoforge) exclude("fabric.mod.json") else exclude("META-INF/neoforge.mods.toml", "tactile_controller-neoforge.mixins.json")
    // Accessors for the container screens that draw their recipes by hand, which 26.4 replaced with widgets
    val oldMixins = if (sc.current.parsed >= "26.4") emptyList() else listOf("RecipeBookAccessor", "RecipeBookPageAccessor",
        "OverlayRecipeAccessor", "StonecutterScreenAccessor", "LoomScreenAccessor", "MerchantScreenAccessor", "SignScreenAccessor", "SignLiftMixin").map { "old.$it" }
    val muchOlderMixins = if (sc.current.parsed >= "1.21.9") listOfNotNull("DialogScreenAccessor", "old.ScrollAreaMixin".takeIf { sc.current.parsed < "26.1" }) else listOf("BookEditScreenAccessor", "BookEditScreenMixin",
        "SelectionListMixin", "ScrollWidgetMixin", "ShiftKeyMixin", "SprintKeyMixin").map { "old.$it" }
    val textFocusMixin = if (sc.current.parsed >= "26.3") "TextInputManagerAccessor" else if (sc.current.parsed >= "26.1") "old.TextFocusMixin"
        else "old.ReiTextFocusMixin"
    val mixins = mapOf("java" to "JAVA_$java",
        "version_mixins" to (oldMixins + muchOlderMixins + textFocusMixin).joinToString("") { ", \"$it\"" })
    inputs.properties(mixins)
    filesMatching("*.mixins.json") { expand(mixins) }
}

// Fabric's client test API doesn't exist for 1.21.1, or for NeoForge: the tests bring a small stand-in, in fabric.test.old.
// On NeoForge fabric.mod.json stays in the test mod as the list of test classes.
tasks.named<ProcessResources>("processGametestResources") {
    val old = neoforge || sc.current.parsed < "1.21.9"
    val mixins = old || sc.current.parsed < "26.1"
    val props = mapOf(
        "old_runner" to if (old) ", \"io.github.aplite36.tactile.fabric.test.old.FabricRunner\"" else "",
        "old_mixins" to if (mixins) "\"tactile-gametest.mixins.json\"" else "",
        "test_mixins" to (if (old) listOf("CreateWorldScreenInvoker", "MinecraftMixin", "IntegratedServerMixin", "DedicatedServerMixin", "InputConstantsMixin",
            "WindowMixin", "OptionsMixin", "ServerMainMixin", "ServerDataMixin") + (if (neoforge) listOf("ServerStopMixin") else emptyList()) else listOf("NetworkSynchronizerMixin", "ServerChunksMixin")).joinToString { "\"$it\"" },
        "test_api" to if (old) "" else ", \"fabric-client-gametest-api-v1\": \"*\"",
        "neoforge_tests" to if (neoforge) ", \"io.github.aplite36.tactile.fabric.test.neoforge.NeoForgeGameTest\"" else "",
    )
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "*.mixins.json")) { expand(props) }
    // -Pquick plays only the basics: enough to show that a finished version works.
    val quick = providers.gradleProperty("quick").isPresent
    inputs.property("quick", quick)
    if (quick) filesMatching("fabric.mod.json") {
        filter { it.replace(Regex(", \"[\\w.]+\\.test\\.(?!Inventory|Settings(?!Files|Looks))\\w+GameTest\""), "") }
    }
    if (!mixins) exclude("tactile-gametest.mixins.json")
    if (!neoforge) exclude("META-INF/neoforge.mods.toml")
}

tasks.withType<Jar>().configureEach {
    from(rootProject.file("LICENSE")) { rename { "LICENSE-tactile" } }
    from(rootProject.file("THIRD-PARTY.txt"))
}
