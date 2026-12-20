import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import groovy.json.JsonOutput
import za.co.neroland.gradle.findPython
import za.co.neroland.gradle.pyenvRoot
import za.co.neroland.gradle.pythonCandidates
import za.co.neroland.gradle.runPythonTool

// Stonecutter controller: the root project's build script (Stonecutter repoints rootProject.buildFileName here).
// The shared node configuration (Java release per line, repositories, common/ processing and renames, resource
// overlays, legacy datapack rewrites, Eclipse projects) is za.co.neroland.controller; this file holds what
// NeroEconomy does differently.
plugins {
    id("za.co.neroland.controller")
}

// The version checked out in the IDE / used by a plain `build`. Switch with the generated
// `stonecutterSwitchTo<v>` tasks (or the IDE button). A string LITERAL: Stonecutter rewrites it in place on switch.
stonecutter active "26.4.1"

neroland {
    dependsOnCore = true
    // NeroEconomy ships no mixins.
    mixinConfigs = emptyList()
    testLoaders = setOf("neoforge", "forge", "fabric")
    // NeoForge mods.toml uses `mandatory` below 1.20.5.
    legacyDependencyBelow = "1.20.5"
    forgeJarJarMetadataSplit = false
    legacyLootMatchTool = false
    syncModels = false
    // genAssets is registered below (its scripts take no --multiloader flag).
    genAssetsScripts = emptyList()

    // Mechanical renames for older lines, applied after Neroland Core's baseline.
    rename("1.20.5", """(?<![.\w])Codec\.lazyInitialized\(""", "za.co.neroland.neroeconomy.economy.LegacyCodec.lazy(")
    rename("1.20.5", """(Type<(\w+Payload)> TYPE = new Type<>\(\s*new ResourceLocation\([^;]+?\))\);""", "\$1, \$2.class);")
    // 26.1 renamed the per-level saved-data registry DimensionDataStorage -> SavedDataStorage.
    rename("26.1", """\bSavedDataStorage\b""", "DimensionDataStorage")
    // 26.1 renamed the container click-type enum ClickType -> ContainerInput (same constants).
    rename("26.1", """\bContainerInput\b""", "ClickType")
    // 26.1 renamed the GUI render callbacks extract*: Screen/Renderable render(..) -> extractRenderState(..),
    // AbstractContainerScreen renderLabels(..) -> extractLabels(..) (same parameters, the graphics type is
    // renamed by Core's baseline). This mod's screens also name the graphics object `extractor`.
    rename("26.1", """\bextractRenderState\(""", "render(")
    rename("26.1", """\bextractLabels\(""", "renderLabels(")
    rename("26.1", """\bextractor\.text\(""", "extractor.drawString(")
    // 26.1 renamed ItemStack.getItemHolder() -> typeHolder() and Entity.getTags() -> entityTags().
    rename("26.1", """\.typeHolder\(\)""", ".getItemHolder()")
    rename("26.1", """\.entityTags\(\)""", ".getTags()")
    // 1.21.5 renamed Entity.moveTo(..) -> snapTo(..) (same overloads).
    rename("1.21.5", """\.snapTo\(""", ".moveTo(")
    // 1.21.11 (with the ResourceLocation -> Identifier rename) renamed the argument type and the buffer helpers too.
    rename("1.21.11", """\bIdentifierArgument\b""", "ResourceLocationArgument")
    rename("1.21.11", """\.readIdentifier\(\)""", ".readResourceLocation()")
    rename("1.21.11", """\.writeIdentifier\(""", ".writeResourceLocation(")
    // 1.21.11 replaced integer permission levels with PermissionCheck/PermissionSet. Before it a player
    // (an Entity) answers hasPermissions(level) and the Commands.LEVEL_* constants are plain ints.
    rename("1.21.11", """Commands\.(LEVEL_\w+)\.check\((\w+)\.permissions\(\)\)""", "\$2.hasPermissions(Commands.\$1)")
    // Commands.hasPermission(level) arrived in 1.21.6; before it the requirement is a plain lambda.
    rename("1.21.6", """Commands\.hasPermission\((Commands\.LEVEL_\w+)\)\.test\((\w+)\)""", "\$2.hasPermission(\$1)")
    rename("1.21.6", """Commands\.hasPermission\((Commands\.LEVEL_\w+)\)""", "source -> source.hasPermission(\$1)")
    // 1.21.5 made Inventory.items private behind getNonEquipmentItems().
    rename("1.21.5", """\.getNonEquipmentItems\(\)""", ".items")
    // 1.21.2 turned Registry lookups into Optionals: get(id) -> Optional<Holder> (was getHolder(id)) and
    // get(TagKey) (was getTag). Runs after Core's getValue -> get rename, whose results are never
    // followed by .map/.orElse/.ifPresent.
    rename("1.21.2", """\b(BuiltInRegistries\.[A-Z_]+)\.get\(TagKey\.create\(""", "\$1.getTag(TagKey.create(")
    rename("1.21.2", """\b(BuiltInRegistries\.[A-Z_]+)\.get\((\w+)\)\.(map|orElse|ifPresent)\(""", "\$1.getHolder(\$2).\$3(")
    rename("1.20.5", """\b(BuiltInRegistries\.ITEM)\.getHolder\((\w+)\)""", "\$1.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, \$2))")
    rename("1.20.5", """\b(player|seller|live)\.registryAccess\(\)""", "\$1.level().registryAccess()")
    rename("1.20.5", """\bItemStack([\.:]+)isSameItemSameComponents\b""", "ItemStack\$1isSameItemSameTags")
    rename("1.20.5", """\.getDefaultMaxStackSize\(\)""", ".getMaxStackSize()")
    rename("1.20.5", """\bplayer\.hasInfiniteMaterials\(\)""", "player.getAbilities().instabuild")
    rename("1.20.5", """\bMath\.ceilDiv\(""", "za.co.neroland.neroeconomy.economy.LegacyMath.ceilDiv(")
    rename("1.20.5", """\.getOrThrow\(\)""", ".getOrThrow(false, message -> { throw new IllegalStateException(message); })")
    // ItemStack.getItemName() arrived in 1.21.2; the item's own description is the same base name.
    rename("1.21.2", """\.getItemName\(\)""", ".getItem().getDescription()")
    // Registry.getTags() streamed (TagKey, HolderSet) pairs before 1.21.2; getTagNames() streams the keys.
    rename("1.21.2", """\.getTags\(\)\.map\(tag -> tag\.key\(\)""", ".getTagNames().map(tag -> tag")
    // 1.21.2 made blocks/items carry their registry key in their Properties (mandatory .setId(key)); before
    // it the method does not exist and the id comes from registration alone.
    rename("1.21.2", """\.setId\(key\)""", "")
}

subprojects {
    val isNode = parent?.parent != null
    if (!isNode) {
        // Loader branch projects are Stonecutter containers, not compilable source sets. Keeping their Java/test
        // tasks disabled makes the root `test` selector exercise only real nodes.
        tasks.withType<JavaCompile>().configureEach { enabled = false }
        tasks.withType<Test>().configureEach { enabled = false }
        return@subprojects
    }

    // 1.20.x: NeroEconomy ships no pack.mcmeta of its own, so write one (the shared rewrite then sets its
    // pack_format and supported_formats).
    if (name == "1.20" || name.startsWith("1.20.")) {
        tasks.named<ProcessResources>("processResources") {
            val pr = this
            doLast {
                File(pr.destinationDir, "pack.mcmeta").writeText(JsonOutput.toJson(mapOf(
                        "pack" to mapOf("description" to "NeroEconomy resources and data", "pack_format" to 0)
                )), Charsets.UTF_8)
            }
        }
    }

    // Before 1.20.5 the shared tests need their resources and JUnit extension auto-detection.
    if (extensions.getByType<StonecutterBuildExtension>().let { it.eval(it.current.version, "<1.20.5") }) {
        the<SourceSetContainer>()["test"].resources.srcDir(rootProject.file("common/src/test/resources"))
        tasks.named<Test>("test") {
            systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
        }
    }

    // Dev-only capture tooling. The flat `neroeconomy:capture` dimension is the backdrop for the /necgallery
    // screenshot harness, which only exists in a development environment. The JSON stays in
    // common/src/main/resources, so every dev run (which reads the processed resources directory, not a jar) still
    // has the dimension, but it is left out of every jar this build produces: a released mod must not add a
    // dimension to players' worlds.
    tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
        exclude("data/neroeconomy/dimension/capture.json")
        // ...and do not leave the emptied `dimension/` folder behind in its place.
        includeEmptyDirs = false
    }
}

// ---------------------------------------------------------------------------
// Regenerate deterministic placeholder textures with the stdlib-only PNG generator.
// Run on demand: `./gradlew genAssets`. Python auto-detected; override -PpythonCmd=.
// ---------------------------------------------------------------------------
tasks.register("genAssets") {
    group = "neroeconomy"
    description = "Regenerate deterministic stdlib-only NeroEconomy PNG assets."
    val repoRoot = rootProject.projectDir
    val pythonOverride = providers.gradleProperty("pythonCmd").orNull
    val pyenv = pyenvRoot()
    doLast {
        val python = findPython(pythonCandidates(pythonOverride, pyenv), repoRoot)
                ?: throw GradleException("genAssets: no Python found; set -PpythonCmd=<path>. pyenv root: $pyenv")
        listOf("tools/gen_textures.py", "tools/gen_gui.py").forEach { script ->
            runPythonTool(python, listOf(script), repoRoot, script)
        }
    }
}
// ---------------------------------------------------------------------------
// Cap the captured gallery screenshots to <=1920px wide and <4 MiB each, IN PLACE, so they're
// gallery-ready (the CurseForge 1920x1080 target + under the 4 MB upload limit) and light in git.
// The capture harness writes at the game window's native resolution, so on a big display the PNGs
// come out 2.5k+ wide and 5-8 MB. Run this after a `/necgallery capture` pass, before committing:
//   ./gradlew compressScreenshots
//   ./gradlew compressScreenshots -PscreenshotArgs="--max-mb 3 --max-width 1600"
// Needs Pillow (pip install Pillow). Python auto-detected (python/py/python3 + pyenv); override
// -PpythonCmd=. Only ever shrinks — images already within the caps are left as-is.
// ---------------------------------------------------------------------------
tasks.register("compressScreenshots") {
    group = "neroeconomy"
    description = "Cap captured gallery screenshots to <=1920px / <4MB in place (tools/compress_screenshots.py)."
    val repoRoot = rootProject.projectDir
    val pythonOverride = providers.gradleProperty("pythonCmd").orNull
    val pyenv = pyenvRoot()
    val extraArgs = providers.gradleProperty("screenshotArgs").getOrElse("").split(' ').filter { it.isNotEmpty() }
    doLast {
        val python = findPython(pythonCandidates(pythonOverride, pyenv), repoRoot)
                ?: throw GradleException("compressScreenshots: no Python found; set -PpythonCmd=<path>. pyenv root: $pyenv")
        runPythonTool(python, listOf("tools/compress_screenshots.py") + extraArgs, repoRoot, "compress_screenshots.py")
    }
}
