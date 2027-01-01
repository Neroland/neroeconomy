import net.fabricmc.loom.api.fabricapi.FabricApiExtension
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

// ------------------------------------------------------------------------------------------------------------
// Gallery capture (DEV ONLY, LOCAL ONLY, Fabric 26.4.1 cell only). A Fabric client game test in its own `gametest`
// source set (fabric/src/gametest) opens the game, builds the gallery scene and writes 1920x1080 PNGs to art/gallery/.
//   ./gradlew :fabric:26.4.1:captureGallery        (see art/gallery/README.md)
// It opens a game window, so it is opt-in: nothing here is a dependency of build/check/assemble/publish, and the
// gametest source set is never packed into `jar`.
// ------------------------------------------------------------------------------------------------------------
if (nerolandNode.mc == "26.4.1") {
    val galleryBranchDir = project.parent!!.projectDir
    (project.extensions.getByName("fabricApi") as FabricApiExtension).configureTests {
        createSourceSet.set(true)
        modId.set("neroeconomy_gallery")
        enableGameTests.set(false)
        enableClientGameTests.set(true)
        eula.set(true)
        clearRunDirectory.set(false) // never let Loom delete a run dir; this one is runs/gallery (ignored)
    }
    sourceSets.maybeCreate("gametest").apply {
        java.setSrcDirs(listOf("$galleryBranchDir/src/gametest/java"))
        resources.setSrcDirs(listOf("$galleryBranchDir/src/gametest/resources"))
    }
    val galleryRunDir = "runs/gallery"
    extensions.getByType<LoomGradleExtensionAPI>().runs.matching { it.name == "clientGameTest" }.configureEach {
        runDir(galleryRunDir)
        property("neroland.gallery.outDir", rootProject.file("art/gallery").absolutePath)
    }
    // Capture runs must not report to Sentry: seed the run dir's mod configs with telemetry off.
    val prepareGalleryRun = tasks.register("prepareGalleryRun") {
        doLast {
            val cfgDir = file("$galleryRunDir/config")
            cfgDir.mkdirs()
            listOf("neroeconomy", "nerolandcore").forEach { id ->
                val f = File(cfgDir, "$id.properties")
                var text = if (f.exists()) f.readText(Charsets.UTF_8) else ""
                text = if (text.contains("telemetryEnabled="))
                    text.replace(Regex("""(?m)^telemetryEnabled=.*$"""), "telemetryEnabled=false")
                else
                    text + "telemetryEnabled=false\n"
                f.writeText(text, Charsets.UTF_8)
            }
            // OpenGL for the capture: the Vulkan backend loses the device on some drivers when a screen opens.
            val options = file("$galleryRunDir/options.txt")
            val backend = "preferredGraphicsBackend:\"opengl\""
            val lines = if (options.exists()) options.readLines(Charsets.UTF_8) else emptyList()
            options.writeText((lines.filterNot { it.startsWith("preferredGraphicsBackend:") } + backend)
                .joinToString("\n", postfix = "\n"), Charsets.UTF_8)
        }
    }
    tasks.matching { it.name == "runClientGameTest" }.configureEach { dependsOn(prepareGalleryRun) }
    tasks.register("captureGallery") {
        group = "gallery"
        description = "Opens the game (Fabric 26.4.1) and captures the gallery images into art/gallery/. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val captureGalleryPath = "${project.path}:captureGallery"
    gradle.taskGraph.whenReady {
        if (hasTask(captureGalleryPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.gallery.capture", "true")
            }
        }
    }

    // The Nero Mods Demo exhibit, through the real world list, picker and demo world; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:captureDemo          (shots go to build/demo-capture/, listed in demo_shots.json)
    val demoOutDir = layout.buildDirectory.dir("demo-capture")
    tasks.register("captureDemo") {
        group = "gallery"
        description = "Opens the game (Fabric 26.4.1), builds the Nero Mods Demo world and screenshots it. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val captureDemoPath = "${project.path}:captureDemo"
    gradle.taskGraph.whenReady {
        if (hasTask(captureDemoPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.demo.capture", "true")
                systemProperty("neroland.demo.outDir", demoOutDir.get().asFile.absolutePath)
            }
        }
    }

    // The screens of player companies and their shares, for the wiki; same rules as captureGallery.
    //   ./gradlew :fabric:26.4.1:captureCompanies     (shots go to build/company-capture/)
    val companyOutDir = layout.buildDirectory.dir("company-capture")
    tasks.register("captureCompanies") {
        group = "gallery"
        description = "Opens the game (Fabric 26.4.1) and screenshots the company and share screens. Local only."
        dependsOn(prepareGalleryRun, "runClientGameTest")
    }
    val captureCompaniesPath = "${project.path}:captureCompanies"
    gradle.taskGraph.whenReady {
        if (hasTask(captureCompaniesPath)) {
            tasks.named<JavaExec>("runClientGameTest").configure {
                systemProperty("neroland.company.capture", "true")
                systemProperty("neroland.company.outDir", companyOutDir.get().asFile.absolutePath)
            }
        }
    }
}
