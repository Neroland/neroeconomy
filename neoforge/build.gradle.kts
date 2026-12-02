import za.co.neroland.gradle.nerolandNode

// A NeoForge node (:neoforge:<mc>). Everything shared - ModDevGradle, the jar name, common/ source, Maven
// publishing, Neroland Core, Sentry JarJar, JEI/EMI, unit tests, neoforge.mods.toml tokens, runs, ecjCheck - is
// za.co.neroland.neoforge; this file holds what NeroEconomy does differently.
//
// 26.2 note: until NeoForge 26.2 is on the public Maven, self-build the 26.2.x branch
// (`./gradlew :neoforge:publishToMavenLocal`) and set neo_version_26.2 to the version it prints.
plugins {
    id("za.co.neroland.neoforge")
}

val node = nerolandNode

// The tests compile and run against the whole main classpath (Neroland Core, Sentry), not only Minecraft + NeoForge.
sourceSets.test.get().compileClasspath += sourceSets.main.get().compileClasspath
sourceSets.test.get().runtimeClasspath += sourceSets.main.get().runtimeClasspath
// Benchmarks (tagged 'benchmark') run only when asked for: gradlew <node>:test -Pbenchmarks
tasks.named<Test>("test") { useJUnitPlatform { if (!project.hasProperty("benchmarks")) excludeTags("benchmark") } }

// Floor the NeoForge loader range at the version this cell was compiled against; an older NeoForge cannot supply
// the APIs this jar links to.
node.tokens["neoforge_version_range"] = "[${node.prop("neo_version_${node.mc}")},)"

// NeroEconomy ships no mixins, so the legacy jar manifest names none.
tasks.named<Jar>("jar") { manifest.attributes.remove("MixinConfigs") }
