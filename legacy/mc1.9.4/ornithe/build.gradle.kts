plugins {
    idea
    id("gg.essential.loom")
    id("ploceus") version "1.9-SNAPSHOT"
    id("com.gradleup.shadow")
}

val modId: String = property("mod_id") as String
val modVersion: String = property("mod_version") as String
val minecraftVersion: String = property("minecraft_version") as String
val supportedMinecraftVersions: String = property("supported_minecraft_versions") as String
val loaderVersion: String = property("fabric_loader_version") as String

val shadowBundle = configurations.create("shadowBundle")

loom {
    mixin {
        defaultRefmapName.set("${modId}.refmap.json")
    }
}

ploceus {
    setGeneration(2)
}

dependencies {
    minecraft("com.mojang:minecraft:${minecraftVersion}")
    mappings(ploceus.mcpMappings("snapshot", "1.9.4", "20160627"))

    modImplementation("net.fabricmc:fabric-loader:${loaderVersion}")

    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))
}

tasks.remapJar {
    dependsOn(tasks.shadowJar)
    inputFile.set(tasks.shadowJar.get().archiveFile)

    archiveFileName = "${base.archivesName.get()}.jar"
}

tasks.build {
    dependsOn(tasks.remapJar)
}
