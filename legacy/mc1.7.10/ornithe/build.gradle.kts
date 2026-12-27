import org.gradle.kotlin.dsl.named
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask
import xyz.wagyourtail.unimined.internal.minecraft.MinecraftProvider
import xyz.wagyourtail.unimined.internal.minecraft.patch.fabric.LegacyFabricMinecraftTransformer

plugins {
    idea
    id("xyz.wagyourtail.unimined")
    id("com.github.johnrengelman.shadow")
}

val minecraftVersion: String = property("minecraft_version") as String
val mcpVersion: String = property("mcp_version") as String
val loaderVersion: String = property("fabric_loader_version") as String

val shadowBundle: Configuration by configurations.creating

unimined.minecraft {
    version(minecraftVersion)

    customPatcher(OrnitheFabricMinecraftTransformer(project, this as MinecraftProvider)) {
        loader(loaderVersion)
    }

    mappings {
        searge()
        mcp("stable", mcpVersion)
    }

    defaultRemapJar = true
}

dependencies {
    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))
}

tasks.named<RemapJarTask>("remapJar") {
    dependsOn(tasks.shadowJar)
    asJar {
        inputFile.set(tasks.shadowJar.get().archiveFile)
        archiveFileName = "${base.archivesName.get()}.jar"
        manifest {
            attributes("Calamus-Generation" to "2")
        }
    }
}

tasks.build {
    dependsOn(tasks.named("remapJar"))
}

open class OrnitheFabricMinecraftTransformer(
    project: Project,
    provider: MinecraftProvider
): LegacyFabricMinecraftTransformer(project, provider) {
    override fun addIntermediaryMappings() {
        project.unimined.ornitheMaven()

        provider.mappings {
            mapping("net.ornithemc:calamus-intermediary-gen2:1.7.10:v2", "calamus") {
                provides("calamus", false)
                mapNamespace("intermediary", "calamus")
            }
        }
    }

    override val defaultProdNamespace: String
        get() = "calamus"
}
