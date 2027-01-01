import org.gradle.kotlin.dsl.named
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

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
        mixinConfig("${modId}.mixins.json")
    }
}

repositories {
    maven("https://jitpack.io")
}

dependencies {
    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))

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

tasks.withType(org.gradle.jvm.tasks.Jar::class) {
    archiveBaseName.set(modId)
    manifest.attributes.run {
        this["FMLCorePluginContainsFMLMod"] = "true"
        this["FMLCorePlugin"] = "link.e4mc.core.E4mcClientForgeCore"
        this["TweakOrder"] = "-100000"
        this["ForceLoadAsMod"] = "true"
        this["TweakClass"] = "org.spongepowered.asm.launch.MixinTweaker"
        this["MixinConfigs"] = "${modId}.mixins.json"
    }
}

tasks.named<RemapJarTask>("remapJar") {
    dependsOn(tasks.shadowJar)
    asJar {
        inputFile.set(tasks.shadowJar.get().archiveFile)
        archiveFileName = "${base.archivesName.get()}.jar"
    }

    // Forge 1.6.4 reads mod classes with its ASM 4.1-based transformers before Mixin.
    // Emit the mixin classes as Java 7 class files (no Java 8 bytecode features are used there).
    doLast {
        val outJar = tasks.named<RemapJarTask>("remapJar").get().asJar.archiveFile.get().asFile
        if (!outJar.exists()) return@doLast
        val tempFile = File(outJar.parentFile, "${outJar.name}.tmp")
        ZipFile(outJar).use { input ->
            ZipOutputStream(tempFile.outputStream().buffered()).use { output ->
                val entries = input.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    var bytes = input.getInputStream(entry).use { it.readBytes() }
                    if (entry.name.startsWith("link/e4mc/mixin/") && entry.name.endsWith(".class") && bytes.size >= 8) {
                        val major = ((bytes[6].toInt() and 0xFF) shl 8) or (bytes[7].toInt() and 0xFF)
                        if (major > 51) {
                            bytes[6] = 0
                            bytes[7] = 51
                        }
                    }
                    val newEntry = ZipEntry(entry.name)
                    newEntry.time = entry.time
                    output.putNextEntry(newEntry)
                    output.write(bytes)
                    output.closeEntry()
                }
            }
        }
        Files.move(tempFile.toPath(), outJar.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

tasks.build {
    dependsOn(tasks.named("remapJar"))
}
