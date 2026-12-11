// Build script for the NeoForge version (1.21.1-neoforge); the Fabric versions use build.gradle.kts.
// Stonecutter runs it in versions/1.21.1-neoforge/.
plugins {
	// ModDevGradle (https://github.com/neoforged/ModDevGradle)
	id("net.neoforged.moddev")
}

// Jar: blockflight-<mod version>+<minecraft>-neoforge.jar, e.g. blockflight-0.5.1+1.21.1-neoforge.jar
version = "${sc.properties["mod.version"]}+${sc.current.project}"
base.archivesName = sc.properties["mod.id"]

val requiredJava = JavaVersion.VERSION_21

// Same layout as the Fabric build: common code in main, client-only code in client.
val client: SourceSet by sourceSets.creating {
	compileClasspath += sourceSets.main.get().output
	runtimeClasspath += sourceSets.main.get().output
}

neoForge {
	version = sc.properties["deps.neoforge"].toString()

	mods {
		create("blockflight") {
			sourceSet(sourceSets.main.get())
			sourceSet(client)
		}
	}

	runs {
		create("client") {
			client()
			sourceSet = client
			gameDirectory = rootProject.file("run/neoforge")
		}
		create("server") {
			server()
			sourceSet = client
			gameDirectory = rootProject.file("run/neoforge-server")
			programArgument("--nogui")
		}
	}
}

// TaCZ (guns) in the dev client/server with -Ptacz, to test mobs firing TaCZ guns at drones. The mod only talks to it by
// reflection. An add-on that arms mobs with TaCZ guns can be added from a local jar: -PtaczAddon=/path/to/addon.jar
repositories {
	exclusiveContent {
		forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
		filter { includeGroup("maven.modrinth") }
	}
}

neoForge.addModdingDependenciesTo(client)
neoForge.addModdingDependenciesTo(sourceSets.test.get())

dependencies {
	// Nullness annotations: Minecraft 1.21.1 doesn't ship them; they are only needed for compiling.
	compileOnly("org.jspecify:jspecify:1.0.0")
	"clientCompileOnly"("org.jspecify:jspecify:1.0.0")
	testCompileOnly("org.jspecify:jspecify:1.0.0")

	if (providers.gradleProperty("tacz").isPresent) {
		"clientRuntimeOnly"("maven.modrinth:timeless-and-classics-zero:${sc.properties["deps.tacz"]}") { isTransitive = false }
		providers.gradleProperty("taczAddon").orNull?.let { "clientRuntimeOnly"(files(it)) }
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
		filesMatching(listOf("META-INF/neoforge.mods.toml", "*.mixins.json")) {
			expand(props)
		}
		exclude("fabric.mod.json")
		// Recipes are written in the 1.21.2+ format, where an ingredient is just the item id. 1.21.1 wants
		// {"item": "<id>"}: rewrite the shaped recipes' key entries ("X": "ns:id") and the shapeless ingredient lists.
		val ingredient = Regex("""^(\s*)("[^"]": )?"([a-z0-9_.-]+:[a-z0-9_/.-]+)"(,?)$""")
		filesMatching("data/*/recipe/*.json") {
			filter { line ->
				ingredient.matchEntire(line)?.let { m ->
					val (indent, key, id, comma) = m.destructured
					"$indent$key{\"item\": \"$id\"}$comma"
				} ?: line
			}
		}
	}

	test {
		useJUnitPlatform()
	}

	// One jar with both source sets, like Loom's split source sets.
	jar {
		from(client.output)
		from(rootProject.file("LICENSE")) {
			rename { "${it}_blockflight" }
		}
	}

	named<Jar>("sourcesJar") {
		from(client.allSource)
	}

	// Builds this version's jar and copies it to build/libs/<mod version>/ in the root project.
	register<Copy>("buildAndCollect") {
		group = "build"
		description = "Builds the mod jar and copies it to build/libs/<mod version>/"
		from(jar.flatMap { it.archiveFile }, named<Jar>("sourcesJar").flatMap { it.archiveFile })
		into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
	}
}
