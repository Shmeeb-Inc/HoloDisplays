plugins {
    `java-library`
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
