import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.plugins.ide.eclipse.model.Classpath
import org.gradle.plugins.ide.eclipse.model.EclipseModel
import org.gradle.plugins.ide.eclipse.model.SourceFolder
import java.io.File
import java.util.Properties
import java.util.regex.Pattern

// =====================================================================
// Stonecutter controller — this IS the root project's build script.
// (Stonecutter repoints rootProject.buildFileName here, so the root
// build config lives in this file.)
//
// Holds: (a) the active version checked out in the IDE, (b) the shared
// config applied to every loader node, (c) the shared-common source roots.
// =====================================================================
plugins {
    id("dev.kikugie.stonecutter")
}

// The version checked out in the IDE / used by a plain `build`. Switch with the
// generated `stonecutterSwitchTo26_1_2` / `...26_2` tasks (or the IDE button).
// A string LITERAL — Stonecutter rewrites it in place on switch.
stonecutter active "26.2"

allprojects {
    group = rootProject.property("mod_group_id")!!
    version = rootProject.property("mod_version")!!
}

// Mechanical renames for Minecraft lines older than the source state (the source is written for 26.x).
// Applied, in order, to the shared common/ Java source of every node whose version is below `below`,
// AFTER Stonecutter's own //? processing. Only for pure renames Mojang made with no behaviour change;
// anything else uses //? if blocks in the source. Loader src/ trees do NOT get these (use //? there).
// `from` is a Java regex and `to` a Java replacement string (`$1` = group 1), exactly as
// String.replaceAll reads them.
data class LegacyRename(val below: String, val from: String, val to: String)

val legacyRenames = listOf(
    // 1.21.11 renamed ResourceLocation -> Identifier and ResourceKey.location() -> identifier().
    LegacyRename("1.21.11", """\bIdentifier\b""", "ResourceLocation"),
    LegacyRename("1.21.11", """\.identifier\(\)""", ".location()"),
    LegacyRename("1.21", """\b((?:net\.minecraft\.resources\.)?ResourceLocation)\s*\.(?:fromNamespaceAndPath|parse|withDefaultNamespace)\(""", "new \$1("),
    LegacyRename("1.20.5", """import net\.minecraft\.network\.RegistryFriendlyByteBuf;""", "import net.minecraft.network.FriendlyByteBuf;"),
    LegacyRename("1.20.5", """\bRegistryFriendlyByteBuf\b""", "FriendlyByteBuf"),
    LegacyRename("1.20.5", """import net\.minecraft\.network\.codec\.StreamCodec;""", "import za.co.neroland.nerolandcore.network.legacy.LegacyStreamCodec;"),
    LegacyRename("1.20.5", """\bStreamCodec\b""", "LegacyStreamCodec"),
    LegacyRename("1.20.5", """import net\.minecraft\.network\.protocol\.common\.custom\.CustomPacketPayload;""", "import za.co.neroland.nerolandcore.network.legacy.LegacyPayload;"),
    LegacyRename("1.20.5", """(?<![.\w])CustomPacketPayload\b""", "LegacyPayload"),
    LegacyRename("1.20.5", """(?<![.\w])Codec\.lazyInitialized\(""", "za.co.neroland.neroeconomy.economy.LegacyCodec.lazy("),
    LegacyRename("1.20.5", """(Type<(\w+Payload)> TYPE = new Type<>\(\s*new ResourceLocation\([^;]+?\))\);""", "\$1, \$2.class);"),
    // 26.1 renamed GuiGraphics -> GuiGraphicsExtractor and its drawString(..) -> text(..). The text()
    // rename is keyed on the receiver names this codebase uses for the graphics object (g / graphics).
    LegacyRename("26.1", """\bGuiGraphicsExtractor\b""", "GuiGraphics"),
    // 1.21.1-1.21.4 have no SavedDataType and an abstract NBT SavedData.save(..). Core ships look-alikes
    // in data.compat; stores are declared through data.SavedDataCompat, so only these two lines differ.
    LegacyRename("1.21.5", """import net\.minecraft\.world\.level\.saveddata\.SavedDataType;""", "import za.co.neroland.nerolandcore.data.compat.SavedDataType;"),
    LegacyRename("1.21.5", """(\bclass\s+\w+\s+)extends\s+SavedData\b""", "\$1extends za.co.neroland.nerolandcore.data.compat.CodecSavedData"),
    LegacyRename("26.1", """\b(g|graphics|guiGraphics)\.text\(""", "\$1.drawString("),
    // 1.21.2 renamed Registry.get(ResourceLocation|ResourceKey) -> getValue(..) (same arguments, same result).
    // Keyed on BuiltInRegistries receivers so Map.Entry/BlockState getValue(..) calls are left alone.
    LegacyRename("1.21.2", """\b(BuiltInRegistries\.[A-Z_]+)\.getValue\(""", "\$1.get("),
    // 1.21.1-1.21.5 have no ValueInput/ValueOutput (block entities load/save a CompoundTag + registry
    // lookup). Core ships look-alikes in data.compat; the save/load overrides themselves are //? blocks.
    LegacyRename("1.21.6", """import net\.minecraft\.world\.level\.storage\.ValueInput;""", "import za.co.neroland.nerolandcore.data.compat.ValueInput;"),
    LegacyRename("1.21.6", """import net\.minecraft\.world\.level\.storage\.ValueOutput;""", "import za.co.neroland.nerolandcore.data.compat.ValueOutput;"),
    // Loader APIs renamed for 26.1: Fabric Transfer's ContainerStorage was InventoryStorage, the payload
    // registries were playS2C/playC2S; Forge's ModList was an instance (ModList.get()).
    LegacyRename("26.1", """\bContainerStorage\b""", "InventoryStorage"),
    LegacyRename("26.1", """PayloadTypeRegistry\.clientboundPlay\(\)""", "PayloadTypeRegistry.playS2C()"),
    LegacyRename("26.1", """PayloadTypeRegistry\.serverboundPlay\(\)""", "PayloadTypeRegistry.playC2S()"),
    LegacyRename("26.1", """\bModList\.(getMods|isLoaded|getModContainerById)\(""", "ModList.get().\$1("),
    // --- NeroEconomy additions (keep Core's list above identical) ---
    // 26.1 renamed the per-level saved-data registry DimensionDataStorage -> SavedDataStorage.
    LegacyRename("26.1", """\bSavedDataStorage\b""", "DimensionDataStorage"),
    // 26.1 renamed the container click-type enum ClickType -> ContainerInput (same constants).
    LegacyRename("26.1", """\bContainerInput\b""", "ClickType"),
    // 26.1 renamed the GUI render callbacks extract*: Screen/Renderable render(..) -> extractRenderState(..),
    // AbstractContainerScreen renderLabels(..) -> extractLabels(..) (same parameters, the graphics type is
    // renamed above). This mod's screens also name the graphics object `extractor`.
    LegacyRename("26.1", """\bextractRenderState\(""", "render("),
    LegacyRename("26.1", """\bextractLabels\(""", "renderLabels("),
    LegacyRename("26.1", """\bextractor\.text\(""", "extractor.drawString("),
    // 26.1 renamed ItemStack.getItemHolder() -> typeHolder() and Entity.getTags() -> entityTags().
    LegacyRename("26.1", """\.typeHolder\(\)""", ".getItemHolder()"),
    LegacyRename("26.1", """\.entityTags\(\)""", ".getTags()"),
    // 1.21.5 renamed Entity.moveTo(..) -> snapTo(..) (same overloads).
    LegacyRename("1.21.5", """\.snapTo\(""", ".moveTo("),
    // 1.21.11 (with the ResourceLocation -> Identifier rename above) renamed the argument type and the
    // buffer helpers too.
    LegacyRename("1.21.11", """\bIdentifierArgument\b""", "ResourceLocationArgument"),
    LegacyRename("1.21.11", """\.readIdentifier\(\)""", ".readResourceLocation()"),
    LegacyRename("1.21.11", """\.writeIdentifier\(""", ".writeResourceLocation("),
    // 1.21.11 replaced integer permission levels with PermissionCheck/PermissionSet. Before it a player
    // (an Entity) answers hasPermissions(level) and the Commands.LEVEL_* constants are plain ints.
    LegacyRename("1.21.11", """Commands\.(LEVEL_\w+)\.check\((\w+)\.permissions\(\)\)""", "\$2.hasPermissions(Commands.\$1)"),
    // Commands.hasPermission(level) arrived in 1.21.6; before it the requirement is a plain lambda.
    LegacyRename("1.21.6", """Commands\.hasPermission\((Commands\.LEVEL_\w+)\)\.test\((\w+)\)""", "\$2.hasPermission(\$1)"),
    LegacyRename("1.21.6", """Commands\.hasPermission\((Commands\.LEVEL_\w+)\)""", "source -> source.hasPermission(\$1)"),
    // 1.21.5 made Inventory.items private behind getNonEquipmentItems().
    LegacyRename("1.21.5", """\.getNonEquipmentItems\(\)""", ".items"),
    // 1.21.2 turned Registry lookups into Optionals: get(id) -> Optional<Holder> (was getHolder(id)) and
    // get(TagKey) (was getTag). Runs after Core's getValue -> get rename, whose results are never
    // followed by .map/.orElse/.ifPresent.
    LegacyRename("1.21.2", """\b(BuiltInRegistries\.[A-Z_]+)\.get\(TagKey\.create\(""", "\$1.getTag(TagKey.create("),
    LegacyRename("1.21.2", """\b(BuiltInRegistries\.[A-Z_]+)\.get\((\w+)\)\.(map|orElse|ifPresent)\(""", "\$1.getHolder(\$2).\$3("),
    LegacyRename("1.20.5", """\b(BuiltInRegistries\.ITEM)\.getHolder\((\w+)\)""", "\$1.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, \$2))"),
    LegacyRename("1.20.5", """\b(player|seller|live)\.registryAccess\(\)""", "\$1.level().registryAccess()"),
    LegacyRename("1.20.5", """\bItemStack([\.:]+)isSameItemSameComponents\b""", "ItemStack\$1isSameItemSameTags"),
    LegacyRename("1.20.5", """\.getDefaultMaxStackSize\(\)""", ".getMaxStackSize()"),
    LegacyRename("1.20.5", """\bplayer\.hasInfiniteMaterials\(\)""", "player.getAbilities().instabuild"),
    LegacyRename("1.20.5", """\bMath\.ceilDiv\(""", "za.co.neroland.neroeconomy.economy.LegacyMath.ceilDiv("),
    LegacyRename("1.20.5", """\.getOrThrow\(\)""", ".getOrThrow(false, message -> { throw new IllegalStateException(message); })"),
    // ItemStack.getItemName() arrived in 1.21.2; the item's own description is the same base name.
    LegacyRename("1.21.2", """\.getItemName\(\)""", ".getItem().getDescription()"),
    // Registry.getTags() streamed (TagKey, HolderSet) pairs before 1.21.2; getTagNames() streams the keys.
    LegacyRename("1.21.2", """\.getTags\(\)\.map\(tag -> tag\.key\(\)""", ".getTagNames().map(tag -> tag"),
    // 1.21.2 made blocks/items carry their registry key in their Properties (mandatory .setId(key)); before
    // it the method does not exist and the id comes from registration alone. (Same rule as NeroDecor.)
    LegacyRename("1.21.2", """\.setId\(key\)""", ""),
)

fun applyRenames(text: String, renames: List<LegacyRename>): String =
    renames.fold(text) { t, r -> Pattern.compile(r.from).matcher(t).replaceAll(r.to) }

fun renamesKey(renames: List<LegacyRename>): String = renames.joinToString("|") { "${it.from}->${it.to}" }

// Shared common source — pulled into every loader node (single copy -> no drift).
// Dynamic, machine-independent paths (resolved from rootProject.projectDir). The loader scripts read
// them as rootProject.extra["commonJava"] / rootProject.extra["commonResources"].
val commonJava = "${rootProject.projectDir}/common/src/main/java"
val commonResources = "${rootProject.projectDir}/common/src/main/resources"
extra["commonJava"] = commonJava
extra["commonResources"] = commonResources

// ---------------------------------------------------------------------------
// JSON helpers for the build-time datapack rewrites below. JsonSlurper/JsonOutput are Groovy's, which
// Gradle always ships, so the generated files are byte-identical to the Groovy build's.
// ---------------------------------------------------------------------------

@Suppress("UNCHECKED_CAST")
fun jsonMap(v: Any?): MutableMap<String, Any?> = v as MutableMap<String, Any?>

@Suppress("UNCHECKED_CAST")
fun jsonMapOrNull(v: Any?): MutableMap<String, Any?>? = v as? MutableMap<String, Any?>

fun relPath(root: File, f: File): String = root.toPath().relativize(f.toPath()).toString().replace('\\', '/')

// ---------------------------------------------------------------------------
// Python helpers for the on-demand asset tasks at the bottom (genAssets, compressScreenshots).
// Python is auto-detected (python/py/python3 + pyenv shims); override with -PpythonCmd=<path>.
// ---------------------------------------------------------------------------
val isWindows = System.getProperty("os.name").lowercase().contains("win")

fun pyenvRoot(): String? {
    var root = System.getenv("PYENV_ROOT") ?: System.getenv("PYENV")
    if (root.isNullOrEmpty() && !System.getenv("USERPROFILE").isNullOrEmpty()) {
        root = System.getenv("USERPROFILE") + "\\.pyenv\\pyenv-win"
    }
    if (root.isNullOrEmpty() && !System.getenv("HOME").isNullOrEmpty()) {
        root = System.getenv("HOME") + "/.pyenv"
    }
    return root
}

data class ProcResult(val exit: Int, val out: String, val err: String)

/** Runs a command in `dir`, draining stdout/stderr (so a chatty child never blocks), and waits for it. */
fun runCommand(command: List<String>, dir: File): ProcResult {
    val full = if (isWindows) listOf("cmd", "/c") + command else command
    val proc = ProcessBuilder(full).directory(dir).start()
    var err = ""
    val errReader = Thread { err = proc.errorStream.bufferedReader().readText() }
    errReader.start()
    val out = proc.inputStream.bufferedReader().readText()
    errReader.join()
    return ProcResult(proc.waitFor(), out, err)
}

/** The Python commands tried, in order: -PpythonCmd, python/py/python3, then the pyenv shim and binary. */
fun pythonCandidates(pythonOverride: String?, pyenv: String?): List<List<String>> {
    val candidates = mutableListOf<List<String>>()
    if (!pythonOverride.isNullOrEmpty()) {
        candidates += listOf(pythonOverride)
    }
    candidates += listOf(listOf("python"), listOf("py"), listOf("python3"))
    if (!pyenv.isNullOrEmpty()) {
        val r = pyenv.replace(Regex("""[\\/]+$"""), "")
        candidates += listOf(r + (if (isWindows) "\\shims\\python.bat" else "/shims/python"))
        candidates += listOf(r + (if (isWindows) "\\bin\\python.exe" else "/bin/python"))
    }
    return candidates
}

fun findPython(repoRoot: File, candidates: List<List<String>>): List<String>? {
    for (c in candidates) {
        try {
            if (runCommand(c + "--version", repoRoot).exit == 0) {
                return c
            }
        } catch (ignored: Exception) {
        }
    }
    return null
}

/** Runs one repo Python tool, echoing its stdout and failing the build (with its stderr) on a non-zero exit. */
fun runPythonTool(python: List<String>, args: List<String>, repoRoot: File, label: String) {
    val proc = runCommand(python + args, repoRoot)
    if (proc.out.isNotEmpty()) {
        println(proc.out.trim())
    }
    if (proc.exit != 0) {
        throw GradleException("$label failed (exit ${proc.exit}):\n${proc.err}")
    }
}

subprojects {
    apply(plugin = "java")

    val java17Versions = listOf("1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4")
    val javaRelease = if (name in java17Versions) 17 else (if (name.startsWith("1.")) 21 else 25)
    extra["javaRelease"] = javaRelease

    configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(javaRelease)
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = javaRelease
    }

    repositories {
        mavenLocal() // Neroland Core (nerolandcore-<loader>-<mc>) published locally; see USING-CORE.md
        // Neroland Core from GitHub Packages — resolves in CI and on fresh clones, where mavenLocal is
        // empty. mavenLocal() above still wins for local devs who run Core's publishToMavenLocal.
        // Auth: gradle props gpr.user/gpr.key, else env GITHUB_ACTOR/GITHUB_TOKEN. Lazy orNull so a
        // local build that resolves Core from mavenLocal never needs a token. See USING-CORE.md.
        maven {
            name = "NerolandCoreGitHubPackages"
            url = uri("https://maven.pkg.github.com/Neroland/neroland-core")
            credentials {
                username = providers.gradleProperty("gpr.user").orElse(providers.environmentVariable("GITHUB_ACTOR")).orNull
                password = providers.gradleProperty("gpr.key").orElse(providers.environmentVariable("GITHUB_TOKEN")).orNull
            }
            content { includeGroup("za.co.neroland.nerolandcore") }
        }
        mavenCentral()
        maven("https://maven.fabricmc.net/")
        maven("https://maven.neoforged.net/releases/")
        maven("https://maven.minecraftforge.net/")
        maven { name = "BlameJared"; url = uri("https://maven.blamejared.com/") } // JEI
        // CurseMaven — EMI Unofficial Port (optional EMI compat). Restricted to its group so nothing else resolves here.
        maven {
            name = "CurseMaven"
            url = uri("https://cursemaven.com")
            content { includeGroup("curse.maven") }
        }
    }

    // Generate static Eclipse projects (.project/.classpath) ONLY for the version
    // NODES (:fabric:26.1.2, :neoforge:26.2, :forge:26.2, ...), NOT the branch-parent containers
    // (:fabric / :neoforge / :forge) or root. A node lives INSIDE its branch dir
    // (fabric/versions/26.2); if the branch parent ALSO carried a .project, the redhat
    // Java extension would reject the nested node ("not a valid java project"). Keeping
    // branch parents as plain folders lets VS Code import each node as a standalone project.
    val isNode = parent?.parent != null

    // Stonecutter only preprocesses a node's own src/ tree; the shared common/ source above is spliced
    // in raw, so it could never carry `//? if >=26.3 {` blocks. Route it through Stonecutter's public
    // process() API for every NON-active node (output under build/generated/stonecutter-common/java).
    // The active node keeps the raw folder, so the IDE still edits the real files. Keep common/ in the
    // vcsVersion state, exactly like the loader src/ trees.
    if (isNode && (name == "1.20" || name.startsWith("1.20."))) {
        val common = File(commonResources)
        val legacyItemModels = tasks.register("legacyItemModels") {
            val assets = File(common, "assets/neroeconomy")
            val out = layout.buildDirectory.dir("generated/legacy-item-models")
            inputs.dir(assets)
            outputs.dir(out)
            doLast {
                val destination = out.get().asFile
                project.delete(destination)
                val models = File(destination, "assets/neroeconomy/models/item")
                models.mkdirs()
                (File(assets, "items").listFiles() ?: emptyArray()).filter { it.isFile && Regex(""".*\.json""").matches(it.name) }.forEach { definition ->
                    if (!File(assets, "models/item/${definition.name}").isFile) {
                        val model = jsonMap(jsonMap(JsonSlurper().parse(definition))["model"])
                        val parentModel = model["model"]
                        if (model["type"] != "minecraft:model" || parentModel == null || parentModel == "") {
                            throw GradleException("Unsupported 1.20 item model: ${definition.name}")
                        }
                        File(models, definition.name).writeText(JsonOutput.toJson(mapOf("parent" to parentModel)))
                    }
                }
            }
        }
        the<SourceSetContainer>()["main"].resources.srcDir(files(layout.buildDirectory.dir("generated/legacy-item-models"))
                .builtBy(legacyItemModels))
        val packFormats = mapOf(
                "1.20" to listOf(15, 15), "1.20.1" to listOf(15, 15), "1.20.2" to listOf(18, 18),
                "1.20.3" to listOf(22, 26), "1.20.4" to listOf(22, 26), "1.20.5" to listOf(32, 41), "1.20.6" to listOf(32, 41)
        )[name]
        tasks.named<ProcessResources>("processResources") {
            val pr = this
            inputs.property("packFormats", packFormats)
            doLast {
                File(pr.destinationDir, "pack.mcmeta").writeText(JsonOutput.toJson(mapOf(
                        "pack" to mapOf("description" to "NeroEconomy resources and data", "pack_format" to packFormats!![0],
                               "supported_formats" to packFormats)
                )), Charsets.UTF_8)
            }
            eachFile {
                path = path.replaceFirst(Regex("""^(data/[^/]+/)(advancement|loot_table|recipe)/"""), "\$1\$2s/")
                        .replaceFirst(Regex("""^(data/[^/]+/tags/)(block|entity_type|fluid|item)/"""), "\$1\$2s/")
            }
            includeEmptyDirs = false
        }
    }
    if (isNode && extensions.getByType<StonecutterBuildExtension>().let { it.eval(it.current.version, "<1.20.5") }) {
        the<SourceSetContainer>()["test"].resources.srcDir(rootProject.file("common/src/test/resources"))
        tasks.named<Test>("test") {
            systemProperty("junit.jupiter.extensions.autodetection.enabled", "true")
        }
    }
    if (isNode) {
        afterEvaluate {
            val node = this
            val sc = node.extensions.findByName("stonecutter") as StonecutterBuildExtension?
            if (sc == null || sc.current.isActive) {
                return@afterEvaluate
            }
            val raw = File(commonJava).canonicalFile
            val outRel = "build/generated/stonecutter-common/java"
            val outDir = node.file(outRel)
            // Mechanical renames that apply to this node (see legacyRenames below), in order.
            val renames = legacyRenames.filter { sc.eval(sc.current.version, "<" + it.below) }
            // Preprocess one shared source tree (//? blocks + mechanical renames) into a node-local copy.
            val processTree = { srcRoot: File, dstRel: String ->
                val dstRoot = node.file(dstRel)
                node.delete(dstRoot)
                srcRoot.walkTopDown().filter { it.isFile }.forEach { f ->
                    val rel = relPath(srcRoot, f)
                    val dst = File(dstRoot, rel)
                    if (f.name.endsWith(".java") && f.readText(Charsets.UTF_8).contains("//?")) {
                        sc.process(f, "$dstRel/$rel")
                    } else {
                        dst.parentFile.mkdirs()
                        dst.writeBytes(f.readBytes())
                    }
                    if (f.name.endsWith(".java") && renames.isNotEmpty()) {
                        dst.writeText(applyRenames(dst.readText(Charsets.UTF_8), renames), Charsets.UTF_8)
                    }
                }
            }
            val processCommon = node.tasks.register("stonecutterProcessCommon") {
                group = "stonecutter"
                description = "Preprocesses the shared common/ Java source for this Minecraft version."
                inputs.dir(raw)
                inputs.property("mc", sc.current.version)
                inputs.property("renames", renamesKey(renames))
                outputs.dir(outDir)
                doLast {
                    processTree(raw, outRel)
                }
            }
            // The loader src/ trees are preprocessed by Stonecutter's own stonecutterGenerate task; apply the same
            // mechanical renames to its output so loader code follows the same rules as common/.
            val scGen = node.tasks.findByName("stonecutterGenerate")
            if (scGen != null && renames.isNotEmpty()) {
                scGen.inputs.property("legacyRenames", renamesKey(renames))
                scGen.doLast {
                    scGen.outputs.files.forEach { root ->
                        if (!root.exists()) {
                            return@forEach
                        }
                        root.walkTopDown().filter { it.isFile && it.name.endsWith(".java") }.forEach { f ->
                            val text = f.readText(Charsets.UTF_8)
                            val out = applyRenames(text, renames)
                            if (out != text) {
                                f.writeText(out, Charsets.UTF_8)
                            }
                        }
                    }
                }
            }
            // Re-setting srcDirs resolves every entry to a plain File, which would drop Stonecutter's own
            // task dependency on its generated sources, so re-attach it to the untouched entries.
            val nodeSourceSets = node.the<SourceSetContainer>()
            val scGenerate = node.tasks.findByName("stonecutterGenerate")
            val javaSrc = nodeSourceSets["main"].java
            javaSrc.setSrcDirs(javaSrc.srcDirs.map {
                if (it.canonicalFile == raw) {
                    node.files(outDir).builtBy(processCommon)
                } else if (scGenerate != null) {
                    node.files(it).builtBy(scGenerate)
                } else {
                    it
                }
            })
            // The shared unit tests (common/src/test/java, wired into a node's test source set by its loader
            // build script) are written against the same 26.x source state, so they get the same treatment.
            val rawTest = File("${rootProject.projectDir}/common/src/test/java").canonicalFile
            val testSet = nodeSourceSets.findByName("test")
            if (testSet != null && rawTest.isDirectory && testSet.java.srcDirs.any { it.canonicalFile == rawTest }) {
                val testOutRel = "build/generated/stonecutter-common/test-java"
                val processCommonTest = node.tasks.register("stonecutterProcessCommonTest") {
                    group = "stonecutter"
                    description = "Preprocesses the shared common/ unit-test source for this Minecraft version."
                    inputs.dir(rawTest)
                    inputs.property("mc", sc.current.version)
                    inputs.property("renames", renamesKey(renames))
                    outputs.dir(node.file(testOutRel))
                    doLast {
                        processTree(rawTest, testOutRel)
                    }
                }
                // As for main: keep Stonecutter's own generated test dir wired to the task that produces it.
                val scGenerateTest = node.tasks.findByName("stonecutterGenerateTest")
                testSet.java.setSrcDirs(testSet.java.srcDirs.map {
                    if (it.canonicalFile == rawTest) {
                        node.files(node.file(testOutRel)).builtBy(processCommonTest)
                    } else if (scGenerateTest != null) {
                        node.files(it).builtBy(scGenerateTest)
                    } else {
                        it
                    }
                })
            }
        }
    }

    // Version-specific resource overlays: common/src/main/resources-<mc> is merged OVER the shared
    // common/src/main/resources for every node whose Minecraft version is >= <mc> (later overlays win).
    // Needed where a datapack file's format differs between versions (e.g. 26.3's worldgen/feature).
    if (isNode) {
        afterEvaluate {
            val node = this
            val sc = node.extensions.findByName("stonecutter") as StonecutterBuildExtension?
                    ?: return@afterEvaluate
            val base = File(commonResources).canonicalFile
            val verOf = { d: File -> d.name.substring("resources-".length) }
            val overlays = (base.parentFile.listFiles() ?: emptyArray()).filter {
                it.isDirectory && it.name.startsWith("resources-") && sc.eval(sc.current.version, ">=" + verOf(it))
            }.sortedWith { a, b ->
                val x = verOf(a).split('.').filter { it.isNotEmpty() }.map { it.toInt() }
                val y = verOf(b).split('.').filter { it.isNotEmpty() }.map { it.toInt() }
                val n = maxOf(x.size, y.size)
                var result = 0
                for (i in 0 until n) {
                    val c = (if (i < x.size) x[i] else 0).compareTo(if (i < y.size) y[i] else 0)
                    if (c != 0) {
                        result = c
                        break
                    }
                }
                result
            }
            if (overlays.isEmpty()) {
                return@afterEvaluate
            }
            // Stage ONLY the overlays, and ADD that directory as an extra resource srcDir — never
            // rebuild sourceSets.main.resources.srcDirs. Reading srcDirs resolves every entry to a
            // plain File and discards the task that produces it; re-adding them with a blanket
            // builtBy(stonecutterGenerate) silently replaced generateModMetadata as the producer of
            // the generated manifest, so processResources stopped running it and the jar shipped
            // with no fabric.mod.json / mods.toml. Incremental builds hid it (a manifest from an
            // earlier run was still on disk); clean builds failed.
            val outDir = node.file("build/generated/stonecutter-common/resources")
            val mergeResources = node.tasks.register<Sync>("mergeCommonResources") {
                group = "stonecutter"
                description = "Stages the version-specific common/src/main/resources-<mc> overlays."
                duplicatesStrategy = DuplicatesStrategy.INCLUDE // later overlays win over earlier ones
                overlays.forEach { from(it) }
                into(outDir)
            }
            // Appended last, so on a duplicate path the overlay wins over the shared common resources.
            node.the<SourceSetContainer>()["main"].resources.srcDir(node.files(outDir).builtBy(mergeResources))
            node.tasks.named<ProcessResources>("processResources") {
                duplicatesStrategy = DuplicatesStrategy.INCLUDE
            }
        }
    }
    // Recipe ingredients: 1.21.2 made a bare item id / "#tag" string a valid ingredient, and the source
    // recipes use that short form. For older nodes, rewrite every data/*/recipe/*.json to the
    // {"item": ..} / {"tag": ..} object form at build time (same files, overlaid last so they win), instead
    // of keeping a second hand-written copy of each recipe.
    if (isNode) {
        afterEvaluate {
            val node = this
            val sc = node.extensions.findByName("stonecutter") as StonecutterBuildExtension?
            if (sc == null || !sc.eval(sc.current.version, "<1.21.2")) {
                return@afterEvaluate
            }
            val base = File(commonResources).canonicalFile
            val outDir = node.file("build/generated/legacy-recipes")
            val preComponents = sc.eval(sc.current.version, "<1.20.5")
            val legacyRecipes = node.tasks.register("legacyRecipes") {
                group = "stonecutter"
                description = "Rewrites short-form recipe ingredients to the pre-1.21.2 object form."
                inputs.dir(base)
                inputs.property("preComponents", preComponents)
                outputs.dir(outDir)
                doLast {
                    node.delete(outDir)
                    val slurper = JsonSlurper()
                    fun conv(v: Any?): Any? {
                        if (v is String) {
                            return if (v.startsWith("#")) linkedMapOf("tag" to v.substring(1)) else linkedMapOf("item" to v)
                        }
                        return if (v is List<*>) v.map { conv(it) } else v
                    }
                    val recipePath = Regex("""data/[^/]+/recipe/.+\.json""")
                    val advancementPath = Regex("""data/[^/]+/advancement/.+\.json""")
                    base.walkTopDown().filter { it.isFile }.forEach { f ->
                        val rel = relPath(base, f)
                        val advancement = preComponents && advancementPath.matches(rel)
                        if (!advancement && !recipePath.matches(rel)) {
                            return@forEach
                        }
                        val json = jsonMap(slurper.parse(f))
                        val result = json["result"]
                        if (advancement) {
                            jsonMap(json["criteria"]).values.forEach { c ->
                                val criterion = jsonMap(c)
                                (jsonMapOrNull(criterion["conditions"])?.get("items") as List<*>?)?.forEach { p ->
                                    val predicate = jsonMap(p)
                                    if (predicate["items"] is String) {
                                        predicate["items"] = listOf(predicate["items"])
                                    }
                                }
                            }
                        } else if (preComponents && result is Map<*, *> && result.containsKey("id")) {
                            val r = jsonMap(result)
                            r["item"] = r.remove("id")
                        }
                        val key = json["key"]
                        if (key is Map<*, *>) {
                            json["key"] = jsonMap(key).mapValuesTo(LinkedHashMap()) { conv(it.value) }
                        }
                        val ingredients = json["ingredients"]
                        if (ingredients is List<*>) {
                            json["ingredients"] = ingredients.map { conv(it) }
                        }
                        listOf("ingredient", "template", "base", "addition").forEach { k ->
                            if (json[k] != null) {
                                json[k] = conv(json[k])
                            }
                        }
                        val dst = File(outDir, rel)
                        dst.parentFile.mkdirs()
                        dst.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(json)), Charsets.UTF_8)
                    }
                }
            }
            node.the<SourceSetContainer>()["main"].resources.srcDir(node.files(outDir).builtBy(legacyRecipes))
            node.tasks.named<ProcessResources>("processResources") {
                duplicatesStrategy = DuplicatesStrategy.INCLUDE
            }
        }
    }
    if (isNode) {
        // Dev-only capture tooling. The flat `neroeconomy:capture` dimension is the backdrop for the
        // /necgallery screenshot harness, which only exists in a development environment. The JSON
        // stays in common/src/main/resources, so every dev run (which reads the processed resources
        // directory, not a jar) still has the dimension, but it is left out of every jar this build
        // produces: a released mod must not add a dimension to players' worlds.
        tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
            exclude("data/neroeconomy/dimension/capture.json")
            // ...and do not leave the emptied `dimension/` folder behind in its place.
            includeEmptyDirs = false
        }
    }
    if (isNode) {
        // Compute the unique name HERE (project = the Gradle project); inside
        // `eclipse.project {}` `project` rebinds to the Eclipse model, which has no `parent`.
        val nodeEclipseName = "neroeconomy-${parent!!.name}-$name"
        apply(plugin = "eclipse")
        configure<EclipseModel> {
            project {
                // Multiple nodes share the leaf name ('26.1.2' under fabric/neoforge/forge);
                // give each a unique Eclipse project name.
                name = nodeEclipseName
                // Strip Loom's Buildship nature so VS Code imports the static .classpath
                // instead of attempting a live (failing) Gradle import.
                file {
                    whenMerged(Action<org.gradle.plugins.ide.eclipse.model.Project> {
                        natures.removeAll { it.startsWith("org.eclipse.buildship") }
                        buildCommands.removeAll { it.name.startsWith("org.eclipse.buildship") }
                    })
                }
            }
            // SINGLE SOURCE OF TRUTH: merge tools/ecj.prefs into this node's generated
            // .settings/org.eclipse.jdt.core.prefs so the VS Code Java language server applies the
            // EXACT same compiler-problem severities (and disabled null analysis) as the `ecjCheck`
            // Gradle task. Edit tools/ecj.prefs, re-run `./gradlew eclipse`, reload VS Code.
            jdt {
                file {
                    withProperties {
                        val props = this
                        val prefsFile = rootProject.file("tools/ecj.prefs")
                        if (prefsFile.exists()) {
                            val loaded = Properties()
                            prefsFile.inputStream().use { loaded.load(it) }
                            loaded.stringPropertyNames().forEach { k ->
                                props.setProperty(k, loaded.getProperty(k))
                            }
                        }
                    }
                }
            }
            // De-duplicate source-folder classpath entries. Loom/ModDevGradle + the `eclipse` plugin
            // can emit the SAME generated source dir twice (e.g. build/generated/sources/modMetadata
            // and build/generated/stonecutter/main/resources — once as a real entry, once with
            // excluding="**"), which Eclipse/VS Code rejects as "Build path contains duplicate entry"
            // and refuses to build. Keep one entry per path, preferring the non-excluded (real) one.
            classpath {
                file {
                    whenMerged(Action<Classpath> {
                        val byPath = LinkedHashMap<String, org.gradle.plugins.ide.eclipse.model.ClasspathEntry>()
                        val excludesOf = { e: Any -> if (e is SourceFolder) e.excludes else emptySet<String>() }
                        val pathOf = { e: Any -> (e as org.gradle.plugins.ide.eclipse.model.AbstractClasspathEntry).path }
                        entries.forEach { e ->
                            if (e.kind == "src") {
                                val prev = byPath[pathOf(e)]
                                if (prev == null) {
                                    byPath[pathOf(e)] = e
                                } else {
                                    val prevAll = excludesOf(prev).contains("**")
                                    val curAll = excludesOf(e).contains("**")
                                    if (prevAll && !curAll) {
                                        byPath[pathOf(e)] = e
                                    }
                                }
                            }
                        }
                        val keep = byPath.values.toSet()
                        entries.removeAll { it.kind == "src" && it !in keep }
                    })
                }
            }
        }
    } else {
        // Loader branch projects are Stonecutter containers, not compilable source sets. Keeping
        // their Java/test tasks disabled makes the root `test` selector exercise only real nodes.
        tasks.withType<JavaCompile>().configureEach { enabled = false }
        tasks.withType<Test>().configureEach { enabled = false }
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
        val python = findPython(repoRoot, pythonCandidates(pythonOverride, pyenv))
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
        val python = findPython(repoRoot, pythonCandidates(pythonOverride, pyenv))
                ?: throw GradleException("compressScreenshots: no Python found; set -PpythonCmd=<path>. pyenv root: $pyenv")
        runPythonTool(python, listOf("tools/compress_screenshots.py") + extraArgs, repoRoot, "compress_screenshots.py")
    }
}
