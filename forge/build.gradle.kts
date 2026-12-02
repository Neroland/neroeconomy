import za.co.neroland.gradle.nerolandNode

// A MinecraftForge node (:forge:<mc>). Everything shared - ForgeGradle, JarJar, the legacy renamer, common/ source,
// Maven publishing, Neroland Core, Sentry, JEI/EMI, unit tests, mods.toml tokens, runs, ecjCheck - is
// za.co.neroland.forge; this file holds what NeroEconomy does differently.
plugins {
    id("za.co.neroland.forge")
}

val node = nerolandNode

// NeroEconomy's access transformer applies on Forge too.
val minecraft = extensions.getByType<net.minecraftforge.gradle.MinecraftExtensionForProject>()
minecraft.accessTransformers.from(rootProject.file("common/src/main/resources/META-INF/accesstransformer.cfg"))

// Benchmarks (tagged 'benchmark') run only when asked for: gradlew <node>:test -Pbenchmarks
tasks.named<Test>("test") { useJUnitPlatform { if (!project.hasProperty("benchmarks")) excludeTags("benchmark") } }

// NeroEconomy ships no mixins, so the legacy jar manifest names none.
tasks.named<Jar>("jar") { manifest.attributes.remove("MixinConfigs") }
