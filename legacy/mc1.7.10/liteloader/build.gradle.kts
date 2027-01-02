import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.kotlin.dsl.named
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask

plugins {
    idea
    id("xyz.wagyourtail.unimined")
    id("com.github.johnrengelman.shadow")
}

val modId: String = property("mod_id") as String
val minecraftVersion: String = property("minecraft_version") as String
val mcpVersion: String = property("mcp_version") as String

val shadowBundle: Configuration by configurations.creating

unimined.minecraft {
    version(minecraftVersion)

    mappings {
        searge()
        mcp("stable", mcpVersion)
    }

    defaultRemapJar = true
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
}

// Compile-only stubs for the LiteLoader 1.7.10_04 API. They are excluded from the built mod.
sourceSets.main {
    java {
        srcDir("src/stubs/java")
    }
}

// Mixin 0.7.11 cannot detect the client side on LiteLoader 1.7.10_04, because its LiteLoaderTweaker
// has no getEnvironmentType method. Mixin skips mixins listed under "client" when the side is unknown.
// Generate the LiteLoader mixin config from the common one, moving the "client" mixins into the main list.
val mixinConfigName = "${modId}.mixins.json"
val generateMixinConfig by tasks.registering {
    val commonConfig = project(":common").layout.projectDirectory.file("src/main/resources/$mixinConfigName")
    val outputDir = layout.buildDirectory.dir("generated/liteloaderMixinConfig")
    inputs.file(commonConfig)
    outputs.dir(outputDir)
    doLast {
        @Suppress("UNCHECKED_CAST")
        val config = JsonSlurper().parse(commonConfig.asFile) as MutableMap<String, Any?>
        val mixins = (config["mixins"] as? List<*>)?.filterIsInstance<String>().orEmpty().toMutableList()
        mixins.addAll((config.remove("client") as? List<*>)?.filterIsInstance<String>().orEmpty())
        config["mixins"] = mixins
        val out = outputDir.get().file(mixinConfigName).asFile
        out.parentFile.mkdirs()
        out.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(config)))
    }
}

sourceSets.main {
    resources {
        // Use only this module's resources plus the common resources without the common mixin config.
        setSrcDirs(listOf("src/main/resources"))
    }
}

tasks.processResources {
    from(project(":common").sourceSets["main"].resources) {
        exclude(mixinConfigName)
    }
    from(generateMixinConfig)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
    exclude("com/mumfrey/liteloader/**")
    manifest.attributes.run {
        this["MixinConfigs"] = "${modId}.mixins.json"
        this["Implementation-Version"] = project.property("mod_version").toString()
    }
}

tasks.named<RemapJarTask>("remapJar") {
    dependsOn(tasks.shadowJar)
    asJar {
        inputFile.set(tasks.shadowJar.get().archiveFile)
        archiveFileName = "${base.archivesName.get()}.litemod"
    }
    mixinRemap {
        enableBaseMixin()
    }
}

tasks.build {
    dependsOn(tasks.named("remapJar"))
}
