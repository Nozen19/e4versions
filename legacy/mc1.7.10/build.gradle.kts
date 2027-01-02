import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.support.uppercaseFirstChar
import org.gradle.jvm.tasks.Jar
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask

plugins {
    id("java")
    id("idea")
    id("me.modmuss50.mod-publish-plugin") version "0.8.4"
    id("xyz.wagyourtail.unimined") version "1.4.2-SNAPSHOT" apply false
    id("com.github.johnrengelman.shadow") version "8.1.1" apply false
}

val baseName: String = property("archives_base_name") as String
val supportedMinecraftVersions: String = property("supported_minecraft_versions") as String
val modId: String = property("mod_id") as String
val modVersion: String = property("mod_version") as String
val minecraftVersion: String = property("minecraft_version") as String

version = modVersion
group = "link.e4mc"

subprojects {
    apply(plugin = "java")
    apply(plugin = "me.modmuss50.mod-publish-plugin")
    apply(plugin = "com.github.johnrengelman.shadow")

    project.version = rootProject.version
    project.group = rootProject.group

    tasks.register<Jar>("sourcesJar") {
        archiveClassifier.set("sources")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        from(sourceSets["main"].allSource)
        from(project(":common").sourceSets["main"].allSource)
    }

    repositories {
        mavenCentral()
        maven("https://repo.spongepowered.org/maven/")
        maven("https://repo.sleeping.town/")
        maven("https://raw.githubusercontent.com/BleachDev/cursed-mappings/main/")
    }

    base {
        archivesName.set("${baseName}_${name}-${modVersion}+${supportedMinecraftVersions}")
    }

    tasks.processResources {
        inputs.property("version", modVersion)
        inputs.property("mod_id", modId)

        filesMatching(listOf("mcmod.info", "fabric.mod.json", "litemod.json", "${modId}.mixins.json")) {
            expand(inputs.properties)
        }
    }

    if (name != "common" && name != "neth" && name != "shared") {
        sourceSets.main {
            output.setResourcesDir(sourceSets.main.flatMap { it.java.classesDirectory })
            resources {
                srcDirs(project(":common").sourceSets["main"].resources)
            }
        }

        tasks.named<ShadowJar>("shadowJar") {
            archiveFileName = "${base.archivesName.get()}-all.jar"
            duplicatesStrategy = DuplicatesStrategy.INCLUDE
            filesNotMatching("META-INF/services/**") {
                duplicatesStrategy = DuplicatesStrategy.EXCLUDE
            }
            configurations = listOf(project.configurations.getByName("shadowBundle"))
            doLast {
                configurations.forEach {
                    println("Copying dependencies into mod: ${it.files}")
                }
            }

            exclude("META-INF/maven/**")
            exclude("META-INF/versions/**")
            exclude("META-INF/native-image/**")
            exclude("META-INF/io.netty.versions*")
            exclude("META-INF/services/reactor*")

            relocate("org.tinylog", "link.e4mc.shadow.tinylog")
            relocate("com.electronwill.nightconfig", "link.e4mc.shadow.nightconfig")
            relocate("folk.sisby.kaleido", "link.e4mc.shadow.kaleido")
            relocate("dev.dirs", "link.e4mc.shadow.dirs")

            mergeServiceFiles()
        }
    }

    tasks.withType(JavaCompile::class) {
        options.encoding = "UTF-8"
    }

    java {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8

        toolchain.languageVersion = JavaLanguageVersion.of(8)
    }
}

publishMods {
    type = if (modVersion.contains("-beta")) BETA else STABLE
    changelog = getLatestChangelog()
    val publishVersion = "${modVersion}+${minecraftVersion}-ornithe"
    require(publishVersion.length <= 32) { "Published version '$publishVersion' exceeds Modrinth's 32-character limit." }
    version = publishVersion

    val versions = listOf("1.7.1", "1.7.2", "1.7.3", "1.7.4", "1.7.5", "1.7.6", "1.7.7", "1.7.8", "1.7.9", "1.7.10")

    val modrinthToken = providers.gradleProperty("modrinth.token")
        .orElse(providers.environmentVariable("MODRINTH_TOKEN"))

    val curseforgeToken = providers.gradleProperty("curseforge.token")
        .orElse(providers.environmentVariable("CURSEFORGE_TOKEN"))

    val cfOptions = curseforgeOptions {
        accessToken.set(curseforgeToken)
        projectId.set("1907231")
        // CurseForge rejects some 1.7.x patch entries, so list the compiled release only.
        minecraftVersions.add("1.7.10")
        clientRequired.set(true)
        serverRequired.set(true)
    }

    val mrOptions = modrinthOptions {
        accessToken.set(modrinthToken)
        projectId.set("AxShUC46")
        minecraftVersions.addAll(versions)
    }

    val mrLiteloaderOptions = modrinthOptions {
        accessToken.set(modrinthToken)
        projectId.set("AxShUC46")
        minecraftVersions.add("1.7.10")
    }

    curseforge("curseforgeForge") {
        from(cfOptions)

        val proj = project(":forge")
        val remapJarProvider = proj.provider {
            proj.tasks.named<RemapJarTask>("remapJar")
                .flatMap { it.asJar.archiveFile }
        }.flatMap { it }

        file.set(remapJarProvider)
        version = "${modVersion}+${minecraftVersion}"
        displayName = "e4versions Legacy Forge ${modVersion}+${minecraftVersion}"

        modLoaders.add("forge")

        requires("unimixins")
    }

    modrinth("modrinthForge") {
        from(mrOptions)

        val proj = project(":forge")
        val remapJarProvider = proj.provider {
            proj.tasks.named<RemapJarTask>("remapJar")
                .flatMap { it.asJar.archiveFile }
        }.flatMap { it }

        file.set(remapJarProvider)
        version = "${modVersion}+${minecraftVersion}"
        displayName = "e4versions Legacy Forge ${modVersion}+${minecraftVersion}"

        modLoaders.add("forge")

        requires("unimixins")
    }

    curseforge("curseforgeLiteloader") {
        from(cfOptions)

        val proj = project(":liteloader")
        val remapJarProvider = proj.provider {
            proj.tasks.named<RemapJarTask>("remapJar")
                .flatMap { it.asJar.archiveFile }
        }.flatMap { it }

        file.set(remapJarProvider)
        version = "${modVersion}+${minecraftVersion}"
        displayName = "e4versions Legacy LiteLoader ${modVersion}+${minecraftVersion}"

        modLoaders.add("liteloader")
    }

    modrinth("modrinthLiteloader") {
        from(mrLiteloaderOptions)

        val proj = project(":liteloader")
        val remapJarProvider = proj.provider {
            proj.tasks.named<RemapJarTask>("remapJar")
                .flatMap { it.asJar.archiveFile }
        }.flatMap { it }

        file.set(remapJarProvider)
        version = "${modVersion}+${minecraftVersion}"
        displayName = "e4versions Legacy LiteLoader ${modVersion}+${minecraftVersion}"

        modLoaders.add("liteloader")
    }

    modrinth("modrinthOrnithe") {
        from(mrOptions)

        val proj = project(":ornithe")
        val remapJarProvider = proj.provider {
            proj.tasks.named<RemapJarTask>("remapJar")
                .flatMap { it.asJar.archiveFile }
        }.flatMap { it }

        file.set(remapJarProvider)
        displayName = "e4versions Legacy Ornithe ${modVersion}+${minecraftVersion}"

        modLoaders.add("ornithe")
    }
}

val orderedPublishTaskNames = listOf("publishCurseforgeForge", "publishModrinthForge", "publishModrinthOrnithe", "publishCurseforgeLiteloader", "publishModrinthLiteloader")
tasks.register("publishAllOrdered") {
    group = "publishing"
    description = "Publishes Minecraft ${minecraftVersion}: Forge and LiteLoader to CurseForge and Modrinth, Ornithe to Modrinth (CurseForge does not support Ornithe)."
    dependsOn(orderedPublishTaskNames)
}
orderedPublishTaskNames.zipWithNext().forEach { (previous, next) ->
    tasks.named(next).configure { mustRunAfter(previous) }
}

fun getLatestChangelog(): String {
    val changelogFile = rootProject.rootDir.resolve("../../CHANGELOG.md")
    val lines = if (changelogFile.exists()) changelogFile.readLines() else rootProject.rootDir.resolve("CHANGELOG.md").readLines()
    val changelogLines = mutableListOf<String>()
    var inSegment = false

    for (line in lines) {
        if (line.startsWith("## ")) {
            if (inSegment) break  // next segment started, stop reading
            inSegment = true
        }
        if (inSegment) {
            changelogLines += line
        }
    }

    return changelogLines.joinToString("\n").trim()
}

tasks.register("viewLatestChangelog") {
    group = "documentation"
    description = "Print the topmost single version section from the full CHANGELOG.md file."

    doLast {
        println(getLatestChangelog())
    }
}
