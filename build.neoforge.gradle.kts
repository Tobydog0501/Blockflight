// Build script for the NeoForge versions (<mc>-neoforge: 1.21.1, 1.21.11, 26.3); the Fabric versions use
// build.gradle.kts. Stonecutter runs it once per version in versions/<mc>-neoforge/.
plugins {
	// ModDevGradle (https://github.com/neoforged/ModDevGradle)
	id("net.neoforged.moddev")
}

// Jar: blockflight-<mod version>+<minecraft>-neoforge.jar, e.g. blockflight-0.5.4+1.21.1-neoforge.jar
version = "${sc.properties["mod.version"]}+${sc.current.project}"
base.archivesName = sc.properties["mod.id"]

val requiredJava: JavaVersion = when {
	sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
	else -> JavaVersion.VERSION_21
}
// Run directories: run/neoforge(-server) for 1.21.1 (as before), run/neoforge(-server)-<mc> for the others.
val runSuffix = if (sc.current.version == "1.21.1") "" else "-${sc.current.version}"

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
			gameDirectory = rootProject.file("run/neoforge$runSuffix")
		}
		create("server") {
			server()
			sourceSet = client
			gameDirectory = rootProject.file("run/neoforge-server$runSuffix")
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

	// deps.tacz is only set for 1.21.1.
	if (providers.gradleProperty("tacz").isPresent && sc.current.version == "1.21.1") {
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
			"neoforge" to sc.properties["mod.neoforge_compat"],
			"logo_key" to if (sc.current.parsed >= "26.1") "iconFile" else "logoFile",
		)
		inputs.properties(props)
		// Gradle doesn't see changes to the filters below: bump this when editing them.
		inputs.property("rewrites", 1)
		filesMatching(listOf("META-INF/neoforge.mods.toml", "*.mixins.json")) {
			expand(props)
		}
		exclude("fabric.mod.json", "META-INF/mods.toml")
		// Recipes are written in the 1.21.2+ format, where an ingredient is just the item id. 1.21.1 wants
		// {"item": "<id>"}: rewrite the shaped recipes' key entries ("X": "ns:id") and the shapeless ingredient lists.
		if (sc.current.parsed < "1.21.2") {
			val ingredient = Regex("""^(\s*)("[^"]": )?"([a-z0-9_.-]+:[a-z0-9_/.-]+)"(,?)$""")
			filesMatching("data/*/recipe/*.json") {
				filter { line ->
					ingredient.matchEntire(line)?.let { m ->
						val (indent, key, id, comma) = m.destructured
						"$indent$key{\"item\": \"$id\"}$comma"
					} ?: line
				}
			}
			// Item models are written for 1.21.4 and newer, where items/ says that a slot shows a picture and everything else the 3D model. Before that, a model
			// from NeoForge itself does it: "base" is the 3D model, a block's or one that the mod draws ("builtin/entity", MeshItems), and "gui" the picture.
			filesMatching("assets/blockflight/models/item/*.json") {
				if (!name.endsWith("_slot.json") && !name.endsWith("kamikaze_drone.json")) { // (an old name: it's the 5" drone's model)
					val item = name.removeSuffix(".json")
					// While it's used, the Handheld Jammer has another pose (registered in the client entry point).
					val using = if (item == "handheld_jammer") {
						""""overrides": [{"predicate": {"blockflight:using": 1}, "model": "blockflight:item/${item}_aimed"}], """
					} else ""
					val picture = item.removeSuffix("_aimed")
					val outer = """{"loader": "neoforge:separate_transforms", "gui_light": "front", "textures": {"particle": "blockflight:item/$picture"}, $using""" +
						""""perspectives": {"gui": {"parent": "blockflight:item/${picture}_slot"}}, "base": {"""
					filter { line ->
						when {
							line == "{" -> outer
							line == "}" -> "}}"
							line.startsWith("  \"textures\"") -> "  \"parent\": \"minecraft:builtin/entity\",\n$line"
							else -> line
						}
					}
				}
			}
			// Lamps on blocks shine in the dark: "light_emission" of a box is NeoForge's own setting there.
			filesMatching("assets/blockflight/models/block/*.json") {
				filter { line -> line.replace(Regex(""""light_emission":(\d+)"""), """"neoforge_data":{"block_light":$1,"sky_light":$1}""") }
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
