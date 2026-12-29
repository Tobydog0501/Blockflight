// Build script for the Fabric versions; Stonecutter runs it once per version in versions/<mc>/. The NeoForge versions
// use build.neoforge.gradle.kts.
plugins {
	// Applies the right Loom for the Minecraft version: fabric-loom-remap below 26, fabric-loom from 26 on.
	id("dev.kikugie.loom-back-compat")
}

// Jar: blockflight-<mod version>+<minecraft>.jar, e.g. blockflight-0.11.2+26.3.jar
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = sc.properties["mod.id"]

val requiredJava: JavaVersion = when {
	sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
	else -> JavaVersion.VERSION_21
}

loom {
	splitEnvironmentSourceSets()

	mods {
		create("blockflight") {
			sourceSet(sourceSets["main"])
			sourceSet(sourceSets["client"])
		}
	}

	runConfigs.all {
		// Shares one run directory between versions.
		runDirectory = rootProject.file("run")
	}
}

repositories {
	// Mod Menu (optional: its Configure button opens the Blockflight menu). Exclusive, so Gradle never asks Maven
	// Central (which Loom lists first) for it: a rate-limited Central (HTTP 429 on CI) fails the build outright.
	exclusiveContent {
		forRepository { maven("https://maven.terraformersmc.com/releases") { name = "TerraformersMC" } }
		filter { includeGroup("com.terraformersmc") }
	}
	// Replay Mod, for testing in dev only (-Preplaymod)
	exclusiveContent {
		forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
		filter { includeGroup("maven.modrinth") }
	}
}

fabricApi {
	// Adds a "gametest" source set and the runClientGameTest task (automated in-game smoke test).
	configureTests {
		createSourceSet = true
		modId = "blockflight-gametest"
		enableGameTests = false
		enableClientGameTests = true
		eula = true
	}
}

dependencies {
	minecraft("com.mojang:minecraft:${sc.current.version}")
	// Mojang mappings on obfuscated versions (1.21.x); a no-op from 26.1 on.
	loomx.applyMojangMappings()
	// Use mod* configurations everywhere; loom-back-compat maps them on 26.1+.
	modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")
	// Only the API is compiled against; Mod Menu stays optional at runtime.
	modCompileOnly("com.terraformersmc:modmenu:${sc.properties["deps.modmenu"]}") { isTransitive = false }
	modLocalRuntime("com.terraformersmc:modmenu:${sc.properties["deps.modmenu"]}") { isTransitive = false }
	// Replay Mod in the dev client and game tests with -Preplaymod. The mod only talks to it by reflection.
	if (providers.gradleProperty("replaymod").isPresent) {
		modLocalRuntime("maven.modrinth:replaymod:${sc.properties["deps.replaymod"]}") { isTransitive = false }
	}

	testImplementation(platform("org.junit:junit-bom:${sc.properties["deps.junit"]}"))
	testImplementation("org.junit.jupiter:junit-jupiter")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
	withSourcesJar()
	sourceCompatibility = requiredJava
	targetCompatibility = requiredJava
	toolchain {
		languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
	}
}

tasks {
	withType<JavaCompile>().configureEach {
		options.release = requiredJava.majorVersion.toInt()
		options.encoding = "UTF-8"
		options.compilerArgs.addAll(listOf("-Xmaxerrs", "2000"))
	}

	withType<ProcessResources>().configureEach {
		val props = mapOf(
			"version" to project.version.toString(),
			"minecraft" to sc.properties["mod.mc_compat"],
			"java" to requiredJava.majorVersion,
		)
		inputs.properties(props)
		filesMatching(listOf("fabric.mod.json", "*.mixins.json")) {
			if (!file.path.contains("gametest")) expand(props)
		}
		exclude("META-INF/neoforge.mods.toml", "META-INF/mods.toml")
	}

	test {
		useJUnitPlatform()
	}

	// Without a sound card there'd be no sound engine, and the game test checks sounds too: OpenAL's silent driver is always there.
	withType<JavaExec>().matching { it.name == "runClientGameTest" }.configureEach {
		if (System.getenv("ALSOFT_CONF") == null && System.getenv("ALSOFT_DRIVERS") == null) environment("ALSOFT_DRIVERS", "null")
	}

	withType<Jar>().configureEach {
		from(rootProject.file("LICENSE")) {
			rename { "${it}_blockflight" }
		}
	}

	// Builds this version's jar and copies it to build/libs/<mod version>/ in the root project.
	register<Copy>("buildAndCollect") {
		group = "build"
		description = "Builds the mod jar and copies it to build/libs/<mod version>/"
		from(loomx.modJar.flatMap { it.archiveFile }, loomx.modSourcesJar.flatMap { it.archiveFile })
		into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
	}
}
