import net.fabricmc.loom.api.LoomGradleExtensionAPI
import za.co.neroland.gradle.nerolandNode

// A Fabric node (:fabric:<mc>). Everything shared - Loom (loom-remap on obfuscated lines), common/ source, Maven
// publishing, Neroland Core, Sentry, JEI/EMI, unit tests, fabric.mod.json tokens, runs, ecjCheck - is
// za.co.neroland.fabric; this file holds what NeroEconomy does differently.
plugins {
    id("za.co.neroland.fabric")
}

val node = nerolandNode
val mc = node.mc
val loom = extensions.getByType<LoomGradleExtensionAPI>()

// Benchmarks (tagged 'benchmark') run only when asked for: gradlew <node>:test -Pbenchmarks
tasks.named<Test>("test") { useJUnitPlatform { if (!project.hasProperty("benchmarks")) excludeTags("benchmark") } }

// BlockEntityType's constructor is private only in 26.1-26.1.2. Keep the widening out of every other cell's
// manifest and Loom transform so those cells do not retain obsolete privileged access.
val widened = mc in listOf("26.1", "26.1.1", "26.1.2")
node.tokens["access_widener"] = if (widened) "\"accessWidener\": \"neroeconomy.accesswidener\"," else ""
if (!widened) {
    loom.accessWidenerPath.set(null as RegularFile?)
}
if (node.obfuscated) {
    // The shared convention swaps in a per-line access widener on obfuscated lines; NeroEconomy has none, and
    // its jars keep the (unreferenced) 26.x file as before.
    tasks.named<ProcessResources>("processResources") {
        setExcludes(excludes - "neroeconomy.accesswidener")
    }
}

// The Fabric GameTests are a development aid. They stay compiled into the dev classes, and the generated
// fabric.mod.json keeps their `fabric-gametest` entrypoint so a dev run can execute them, but a released jar carries
// neither: the test class is left out and the entrypoint line is dropped from the manifest as it is packed. (The
// entrypoint sits on its own line, followed by another entry, so removing the line leaves valid JSON; Loom nests
// its jars into the manifest afterwards.)
tasks.named<Jar>("jar") {
    exclude("za/co/neroland/neroeconomy/fabric/NeroEconomyGameTests*.class")
    filesMatching("fabric.mod.json") {
        filter { line: String -> if (line.contains("\"fabric-gametest\"")) null else line }
    }
}
