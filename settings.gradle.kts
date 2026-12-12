pluginManagement {
	repositories {
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
		maven("https://maven.minecraftforge.net/") { name = "MinecraftForge" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie Releases" }
		maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
	}
	plugins {
		// ModDevGradle, for the NeoForge build (build.neoforge.gradle.kts)
		id("net.neoforged.moddev") version "2.0.150"
		// Its legacyforge variant, for the (Minecraft)Forge build (build.forge.gradle.kts)
		id("net.neoforged.moddev.legacyforge") version "2.0.150"
	}
}

plugins {
	// One source tree, one jar per Minecraft version (https://stonecutter.kikugie.dev/)
	id("dev.kikugie.stonecutter") version "0.10.1"
	// Applies fabric-loom-remap below 26 and plain fabric-loom from 26 on (https://codeberg.org/KikuGie/loom-back-compat)
	id("dev.kikugie.loom-back-compat") version "0.4.3"
	// Lets Gradle download the Java toolchains (21 for 1.21.x, 25 for 26.x)
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

stonecutter {
	create(rootProject) {
		// Supported Minecraft versions. Per-version settings live in stonecutter.properties.toml.
		// Fabric (build.gradle.kts):
		versions("1.21.11", "26.3")
		// NeoForge:
		for (mc in listOf("1.21.1", "1.21.11", "26.3")) {
			version("$mc-neoforge", mc).buildscript("build.neoforge.gradle.kts")
		}
		// Forge:
		version("1.20.1-forge", "1.20.1").buildscript("build.forge.gradle.kts")
		// The version the code in src/ is written for when committed to git.
		vcsVersion = "26.3"
	}
}

rootProject.name = "blockflight"
