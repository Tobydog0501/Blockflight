// Build script for the (Minecraft)Forge version (1.20.1-forge); NeoForge uses build.neoforge.gradle.kts and Fabric
// build.gradle.kts. Stonecutter runs it in versions/1.20.1-forge/.
plugins {
	// ModDevGradle's variant for Forge 1.20.1 (https://github.com/neoforged/ModDevGradle/blob/main/LEGACY.md)
	id("net.neoforged.moddev.legacyforge")
}

// Jar: blockflight-<mod version>+1.20.1-forge.jar, e.g. blockflight-0.5.4+1.20.1-forge.jar
version = "${sc.properties["mod.version"]}+${sc.current.project}"
base.archivesName = sc.properties["mod.id"]

val requiredJava = JavaVersion.VERSION_17

// Same layout as the other builds: common code in main, client-only code in client.
val client: SourceSet by sourceSets.creating {
	compileClasspath += sourceSets.main.get().output
	runtimeClasspath += sourceSets.main.get().output
}

legacyForge {
	version = "${sc.current.version}-${sc.properties["deps.forge"]}"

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
			gameDirectory = rootProject.file("run/forge")
		}
		create("server") {
			server()
			sourceSet = client
			gameDirectory = rootProject.file("run/forge-server")
			programArgument("--nogui")
		}
	}
}

// Forge 1.20.1 runs on SRG names: the mixins need refmaps, and the configs are listed in the jar manifest.
mixin {
	add(sourceSets.main.get(), "blockflight.refmap.json")
	add(client, "blockflight.client.refmap.json")
	config("blockflight.mixins.json")
	config("blockflight.client.mixins.json")
}

// TaCZ (guns) in the dev client/server with -Ptacz, like the 1.21.1 NeoForge build. Only talked to by reflection.
repositories {
	exclusiveContent {
		forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
		filter { includeGroup("maven.modrinth") }
	}
}

legacyForge.addModdingDependenciesTo(client)
legacyForge.addModdingDependenciesTo(sourceSets.test.get())

val mixinExtras = "0.4.1"

dependencies {
	annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
	"clientAnnotationProcessor"("org.spongepowered:mixin:0.8.5:processor")

	// Forge 1.20.1 doesn't ship MixinExtras (the client mixins use @ModifyExpressionValue): bundle it.
	compileOnly("io.github.llamalad7:mixinextras-common:$mixinExtras")
	"clientCompileOnly"("io.github.llamalad7:mixinextras-common:$mixinExtras")
	annotationProcessor("io.github.llamalad7:mixinextras-common:$mixinExtras")
	"clientAnnotationProcessor"("io.github.llamalad7:mixinextras-common:$mixinExtras")
	implementation(jarJar("io.github.llamalad7:mixinextras-forge:$mixinExtras")!!)
	// The dev runs start from the client's source set. Without it, they would ignore some of the mixins and fail at others.
	"clientImplementation"("io.github.llamalad7:mixinextras-forge:$mixinExtras")

	// Nullness annotations: Minecraft 1.20.1 doesn't ship them; they are only needed for compiling.
	compileOnly("org.jspecify:jspecify:1.0.0")
	"clientCompileOnly"("org.jspecify:jspecify:1.0.0")
	testCompileOnly("org.jspecify:jspecify:1.0.0")

	if (providers.gradleProperty("tacz").isPresent && sc.properties["deps.tacz"] != null) {
		"modRuntimeOnly"("maven.modrinth:timeless-and-classics-zero:${sc.properties["deps.tacz"]}") { isTransitive = false }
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
			"forge" to sc.properties["mod.forge_compat"],
		)
		inputs.properties(props)
		// Gradle doesn't see changes to the filters below: bump this when editing them.
		inputs.property("rewrites", 4)
		filesMatching(listOf("META-INF/mods.toml", "*.mixins.json")) {
			expand(props)
		}
		exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")
		// No Breeze before 1.21.
		filesMatching("blockflight.mixins.json") {
			filter { line -> if (line.contains("\"BreezeShootMixin\"")) null else line }
		}
		// Point each mixin config at its refmap (the SRG names the jar runs on outside the dev environment).
		filesMatching("*.mixins.json") {
			val refmap = name.removeSuffix(".mixins.json") + ".refmap.json"
			filter { line -> if (line.trim().startsWith("\"package\"")) "$line\n\t\"refmap\": \"$refmap\",\n\t\"minVersion\": \"0.8\"," else line }
		}

		// Recipes are written in the 1.21.2+ format. 1.20.1 wants {"item": "<id>"} ingredients and an "item" result,
		// and Forge reads the result's NBT from "nbt" (the item data is stored under the component ids, see ItemData).
		val ingredient = Regex("""^(\s*)("[^"]": )?"([a-z0-9_.-]+:[a-z0-9_/.-]+)"(,?)$""")
		filesMatching("data/*/recipe/*.json") {
			filter { line ->
				ingredient.matchEntire(line)?.let { m ->
					val (indent, key, id, comma) = m.destructured
					"$indent$key{\"item\": \"$id\"}$comma"
				} ?: line.replace("\"id\": ", "\"item\": ").replace("\"components\": ", "\"nbt\": ")
			}
		}

		// Item models are written for 1.21.4 and newer, where items/ says that a slot shows a picture and everything else the 3D model. Before that, a model
		// from Forge itself does it: "base" is the 3D model, a block's or one that the mod draws ("builtin/entity", MeshItems), and "gui" the picture.
		filesMatching("assets/blockflight/models/item/*.json") {
			if (!name.endsWith("_slot.json") && !name.endsWith("kamikaze_drone.json")) { // (an old name: it's the 5" drone's model)
				val item = name.removeSuffix(".json")
				// While it's used, the Handheld Jammer has another pose (registered in the client entry point).
				val using = if (item == "handheld_jammer") {
					""""overrides": [{"predicate": {"blockflight:using": 1}, "model": "blockflight:item/${item}_aimed"}], """
				} else ""
				val picture = item.removeSuffix("_aimed")
				val outer = """{"loader": "forge:separate_transforms", "gui_light": "front", "textures": {"particle": "blockflight:item/$picture"}, $using""" +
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
		// Lamps on blocks shine in the dark: "light_emission" of a box is Forge's own setting there.
		filesMatching("assets/blockflight/models/block/*.json") {
			filter { line -> line.replace(Regex(""""light_emission":(\d+)"""), """"forge_data":{"block_light":$1,"sky_light":$1}""") }
		}

		// 1.20.1 data pack folders have plural names (renamed last: the filters above match the new names).
		includeEmptyDirs = false
		eachFile {
			path = path.replace("/recipe/", "/recipes/").replace("/advancement/", "/advancements/").replace("/loot_table/", "/loot_tables/")
				.replace("/tags/block/", "/tags/blocks/")
		}

	}

	// Forge 1.20.1 wants a pack.mcmeta in the mod jar (resource pack format 15 = 1.20.1).
	processResources {
		doLast {
			destinationDir.resolve("pack.mcmeta").writeText(
				"""{"pack": {"description": "Blockflight resources", "pack_format": 15}}""" + "\n"
			)
		}
	}

	test {
		useJUnitPlatform()
	}

	// One jar with both source sets.
	jar {
		from(client.output)
		// The client mixins' refmap (MDG only adds main's to the jar).
		from(layout.buildDirectory.file("mixin/blockflight.client.refmap.json"))
		dependsOn(client.classesTaskName)
		// Forge 1.20.1 finds mixin configs through the manifest (mods.toml can't list them yet).
		manifest.attributes("MixinConfigs" to "blockflight.mixins.json,blockflight.client.mixins.json")
		from(rootProject.file("LICENSE")) {
			rename { "${it}_blockflight" }
		}
	}

	named<Jar>("sourcesJar") {
		from(client.allSource)
	}

	// Builds this version's (reobfuscated) jar and copies it to build/libs/<mod version>/ in the root project.
	register<Copy>("buildAndCollect") {
		group = "build"
		description = "Builds the mod jar and copies it to build/libs/<mod version>/"
		from(named<Jar>("reobfJar").flatMap { it.archiveFile }, named<Jar>("sourcesJar").flatMap { it.archiveFile })
		into(rootProject.layout.buildDirectory.dir("libs/${sc.properties["mod.version"]}"))
	}
}
