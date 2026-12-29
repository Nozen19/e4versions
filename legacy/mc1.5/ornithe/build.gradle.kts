import org.gradle.kotlin.dsl.named
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask
import xyz.wagyourtail.unimined.internal.minecraft.MinecraftProvider
import xyz.wagyourtail.unimined.internal.minecraft.patch.fabric.LegacyFabricMinecraftTransformer
import xyz.wagyourtail.unimined.util.FinalizeOnRead
import xyz.wagyourtail.unimined.util.LazyMutable

plugins {
    idea
    id("xyz.wagyourtail.unimined")
    id("com.github.johnrengelman.shadow")
}

val minecraftVersion: String = property("minecraft_version") as String
val loaderVersion: String = property("fabric_loader_version") as String
val forgeVersion: String = property("forge_version") as String

val shadowBundle: Configuration by configurations.creating

unimined.minecraft {
    version(minecraftVersion)

    customPatcher(OrnitheFabricMinecraftTransformer(project, this as MinecraftProvider)) {
        loader(loaderVersion)
    }

    mappings {
        forgeBuiltinMCP(forgeVersion)
    }

    defaultRemapJar = true
}

dependencies {
    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))

    "modImplementation"("net.fabricmc:fabric-loader:${loaderVersion}")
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
            mapping("net.ornithemc:calamus-intermediary-gen2:1.5.2:v2", "calamus") {
                mapNamespace("intermediary", "calamus")
                outputs("calamus", false) { listOf("official") }
            }
        }
    }

    override var prodNamespace by FinalizeOnRead(LazyMutable {
        println(provider.mappings.getNamespaces())
        provider.mappings.getNamespace("calamus")
    })
}
