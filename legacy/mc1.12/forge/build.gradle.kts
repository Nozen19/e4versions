import org.apache.commons.lang3.SystemUtils
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    idea
    java
    id("gg.essential.loom")
    id("com.gradleup.shadow")
}

val modId: String = property("mod_id") as String
val minecraftVersion: String = property("minecraft_version") as String
val forgeVersion: String = property("forge_version") as String

val shadowBundle = configurations.create("shadowBundle")

loom {
    log4jConfigs.from(file("log4j2.xml"))

    runConfigs {
        "client" {
            property("mixin.debug", "true")
            vmArg("--tweakClass=org.spongepowered.asm.launch.MixinTweaker")

            if (SystemUtils.IS_OS_MAC_OSX) {
                vmArgs.remove("-XstartOnFirstThread")
            }
        }
        remove(getByName("server"))
    }

    forge {
        pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter())
        mixinConfig("${modId}.mixins.json")
        mixinConfig("${modId}.forge.mixins.json")
    }

    mixin {
        defaultRefmapName.set("${modId}.refmap.json")
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${minecraftVersion}")
    mappings("de.oceanlabs.mcp:mcp_stable:39-1.12")
    forge("net.minecraftforge:forge:${forgeVersion}")

    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))

    compileOnly("de.maxhenkel.voicechat:voicechat-api:2.5.31")

    implementation("org.spongepowered:mixin:0.7.11-SNAPSHOT") {
        isTransitive = false
    }
    shadowBundle("org.spongepowered:mixin:0.7.11-SNAPSHOT") {
        isTransitive = false
    }

    annotationProcessor("org.ow2.asm:asm-debug-all:5.2")
    annotationProcessor("com.google.guava:guava:32.1.2-jre")
    annotationProcessor("com.google.code.gson:gson:2.8.9")
    annotationProcessor("org.spongepowered:mixin:0.8.5-SNAPSHOT")
}
tasks.withType(org.gradle.jvm.tasks.Jar::class) {
    archiveBaseName.set(modId)
    manifest.attributes.run {
        this["FMLCorePluginContainsFMLMod"] = "true"
        this["ForceLoadAsMod"] = "true"
        this["TweakClass"] = "org.spongepowered.asm.launch.MixinTweaker"
        this["MixinConfigs"] = "${modId}.mixins.json,${modId}.forge.mixins.json"
    }
}

tasks.remapJar {
    dependsOn(tasks.shadowJar)
    inputFile.set(tasks.shadowJar.get().archiveFile)

    archiveFileName = "${base.archivesName.get()}.jar"

    // Essential Loom merges its Mixin 0.8.5 annotation-processor jar into the
    // remapped jar. Forge 1.12.2 reads every class with ASM 5.2 and cannot
    // parse the Java 16 bytecode from Mixin 0.8.5, so restore the shaded Java 8
    // Mixin 0.7.11 classes from the shadow jar afterwards.
    doLast {
        val outJar = tasks.remapJar.get().outputs.files.singleFile
        val shadowJarFile = tasks.shadowJar.get().archiveFile.get().asFile
        val fixedJar = File(outJar.parentFile, outJar.name + ".fixed")
        val seen = HashSet<String>()
        ZipOutputStream(fixedJar.outputStream().buffered()).use { zos ->
            ZipFile(outJar).use { zf ->
                for (entry in zf.entries()) {
                    if (entry.isDirectory || entry.name.startsWith("org/spongepowered/")) continue
                    if (!seen.add(entry.name)) continue
                    val newEntry = ZipEntry(entry.name)
                    newEntry.time = entry.time
                    zos.putNextEntry(newEntry)
                    zf.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            ZipFile(shadowJarFile).use { zf ->
                for (entry in zf.entries()) {
                    if (entry.isDirectory || !entry.name.startsWith("org/spongepowered/")) continue
                    if (!seen.add(entry.name)) continue
                    val newEntry = ZipEntry(entry.name)
                    newEntry.time = entry.time
                    zos.putNextEntry(newEntry)
                    zf.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        fixedJar.copyTo(outJar, overwrite = true)
        fixedJar.delete()
    }
}

tasks.build {
    dependsOn(tasks.remapJar)
}

publishMods {
    file = tasks.remapJar.get().archiveFile
    displayName = "${base.archivesName.get()}.jar"
}
