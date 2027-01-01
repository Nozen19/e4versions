import org.gradle.kotlin.dsl.named
import xyz.wagyourtail.unimined.api.minecraft.task.RemapJarTask

plugins {
    idea
    id("xyz.wagyourtail.unimined")
    id("com.gradleup.shadow")
}

val modId: String = property("mod_id") as String
val minecraftVersion: String = property("minecraft_version") as String
val forgeVersion: String = property("forge_version") as String

val shadowBundle = configurations.create("shadowBundle")

configurations.configureEach {
    resolutionStrategy.force("com.google.code.gson:gson:2.8.0")
}

unimined.minecraft {
    version(minecraftVersion)

    minecraftForge {
        loader(forgeVersion)
        mixinConfig("${modId}.mixins.json")
    }

    mappings {
        intermediary()
        mojmap()
    }

    defaultRemapJar = true

    runs {
        config("client") {
            javaVersion = JavaVersion.VERSION_17
        }
    }
}

repositories {
    maven("https://jitpack.io")
}

val unpackCommonForDev = tasks.register<Copy>("unpackCommonForDev") {
    from(zipTree(project(":common").tasks.named<org.gradle.jvm.tasks.Jar>("shadowJar").get().archiveFile))
    into(sourceSets.main.get().java.classesDirectory)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    exclude("META-INF/**", "com/electronwill/**")
}


dependencies {
    implementation(project(":common", configuration = "noRemap"))
    shadowBundle(project(":common", configuration = "noRemap"))
}

tasks.named("runClient") {
    dependsOn(unpackCommonForDev)
}

tasks.withType<org.gradle.jvm.tasks.Jar>().configureEach {
    manifest.attributes["MixinConfigs"] = "${modId}.mixins.json"
}

tasks.named<RemapJarTask>("remapJar") {
    dependsOn(tasks.shadowJar)
    asJar {
        inputFile.set(tasks.shadowJar.get().archiveFile)
        archiveFileName = "${base.archivesName.get()}.jar"
    }
}

tasks.build {
    dependsOn(tasks.named("remapJar"))
}
