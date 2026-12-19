plugins {
    `java-library`
    `maven-publish`
    id("net.neoforged.moddev") version "2.0.149"
    // Same Kotlin as the runtime Kotlin for Forge ships (kff_version)
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
}

val modVersion = property("mod_version") as String
val mcVersion = property("minecraft_version") as String
val kffVersion = property("kff_version") as String

version = "$modVersion+$mcVersion-neoforge"
group = "dev.furq"
base.archivesName = "holodisplays"

java.toolchain.languageVersion = JavaLanguageVersion.of(21)
kotlin.jvmToolchain(21)

repositories {
    mavenCentral()
    exclusiveContent {
        forRepository { maven("https://thedarkcolour.github.io/KotlinForForge/") }
        filter { includeGroup("thedarkcolour") }
    }
}

configurations.all { resolutionStrategy.cacheChangingModulesFor(0, "seconds") }

neoForge {
    version = property("neo_version") as String
}

dependencies {
    // Kotlin stdlib and kotlinx-serialization come from Kotlin for Forge at runtime
    compileOnly("thedarkcolour:kotlinforforge-neoforge:$kffVersion")
}

tasks.processResources {
    val props = mapOf("version" to modVersion, "kff_version" to kffVersion)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

// Local builds land in NEOFORGE_BUILD_PATH for testserver_pixelmon to collect; Jenkins sets JENKINS
val buildPath = findProperty("NEOFORGE_BUILD_PATH") as String?
val copyToBuildPath by tasks.registering(Copy::class) {
    onlyIf { buildPath != null && System.getenv("JENKINS") == null }
    from(tasks.jar)
    into(buildPath?.replace("%home%", System.getProperty("user.home")) ?: "")
}
tasks.jar { finalizedBy(copyToBuildPath) }

// Git-Commit and Jenkins-Build: testserver_pixelmon boot.sh prints both for every jar it boots
val gitCommit = providers.exec {
    commandLine("git", "-C", rootDir.absolutePath, "rev-parse", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.get().trim()
tasks.withType<Jar>().configureEach {
    manifest.attributes(mapOf(
        "Git-Commit" to gitCommit.ifEmpty { "unknown" },
        "Jenkins-Build" to (System.getenv("BUILD_NUMBER")?.let { "${System.getenv("JOB_NAME")} #$it" } ?: "local"),
    ))
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            // PokeSaga's coordinates, in the same version scheme as the EC mods; the jar keeps its upstream name
            groupId = "net.shmeeb"
            artifactId = "holodisplays"
            version = "$mcVersion-neoforge+$modVersion-SNAPSHOT"
        }
    }
    repositories {
        maven("https://nexus.shmeeb.net/repository/development/") {
            name = "nexus"
            credentials {
                username = findProperty("NEXUS_USERNAME") as String? ?: System.getenv("NEXUS_USERNAME")
                password = findProperty("NEXUS_PASSWORD") as String? ?: System.getenv("NEXUS_PASSWORD")
            }
        }
    }
}
