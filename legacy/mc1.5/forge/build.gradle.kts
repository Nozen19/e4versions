import org.gradle.kotlin.dsl.named
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask

plugins {
    idea
    id("xyz.wagyourtail.unimined")
    id("com.github.johnrengelman.shadow")
}

val modId: String = property("mod_id") as String
val minecraftVersion: String = property("minecraft_version") as String
val forgeVersion: String = property("forge_version") as String

val shadowBundle: Configuration by configurations.creating

unimined.minecraft {
    version(minecraftVersion)

    minecraftForge {
        loader(forgeVersion)
    }
}

repositories {
    maven("https://jitpack.io")
}

dependencies {
    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))

    // Forge 1.4.7 uses its own RelaunchClassLoader, so Mixin cannot bootstrap there.
    // We only bundle Mixin's shaded ASM (org.spongepowered.asm.lib) for our coremod transformers.
    implementation("org.spongepowered:mixin:0.7.11-SNAPSHOT") {
        exclude(module = "launchwrapper")
        exclude(module = "guava")
        exclude(module = "gson")
        exclude(module = "commons-io")
    }
    shadowBundle("org.spongepowered:mixin:0.7.11-SNAPSHOT") {
        exclude(module = "launchwrapper")
        exclude(module = "guava")
        exclude(module = "gson")
        exclude(module = "commons-io")
    }

    implementation("org.apache.logging.log4j:log4j-core:2.3.2")
    implementation("org.apache.logging.log4j:log4j-api:2.3.2")
    shadowBundle("org.apache.logging.log4j:log4j-core:2.3.2")
    shadowBundle("org.apache.logging.log4j:log4j-api:2.3.2")
}

// Forge 1.5.2 ships an ASM version that cannot read Java 8 class files in its deobfuscation remapper.
// The coremod hook class is referenced from transformed Minecraft bytecode, so keep this module on Java 7.
tasks.withType(JavaCompile::class.java).configureEach {
    sourceCompatibility = "1.7"
    targetCompatibility = "1.7"
}

tasks.withType(org.gradle.jvm.tasks.Jar::class) {
    archiveBaseName.set(modId)
    manifest.attributes.run {
        this["FMLCorePlugin"] = "link.e4mc.core.E4mcClientForgeCore"
        this["Implementation-Version"] = project.property("mod_version").toString()
    }
}

tasks.named<RemapJarTask>("remapJar") {
    dependsOn(tasks.shadowJar)
    // The coremod classes are excluded from FML's runtime deobfuscator, so ship them in the
    // same deobfuscated/Searge namespace that FML uses for Minecraft classes at runtime.
    prodNamespace("searge")
    asJar {
        inputFile.set(tasks.shadowJar.get().archiveFile)
        archiveFileName = "${base.archivesName.get()}.jar"
    }
}

tasks.build {
    dependsOn(tasks.named("remapJar"))
}
