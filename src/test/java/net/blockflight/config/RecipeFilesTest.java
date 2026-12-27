package net.blockflight.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The recipes in data/blockflight, and the advancements that unlock them in the recipe book (tools/gen_data.py). */
class RecipeFilesTest {
	private static Path folder(String name) throws URISyntaxException {
		// Plural in the 1.20.1 build.
		URL url = RecipeFilesTest.class.getResource("/data/blockflight/" + name);
		if (url == null) url = RecipeFilesTest.class.getResource("/data/blockflight/" + name.replaceFirst("^(recipe|advancement)", "$1s"));
		assertNotNull(url, "no " + name);
		return Path.of(url.toURI());
	}

	private static Set<String> names(Path folder) throws IOException {
		try (Stream<Path> files = Files.list(folder)) {
			return files.map(f -> f.getFileName().toString().replace(".json", "")).collect(Collectors.toCollection(TreeSet::new));
		}
	}

	private static JsonObject json(Path file) throws IOException {
		return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
	}

	/** Minecraft doesn't show a recipe that nothing unlocks. */
	@Test
	void everyRecipeUnlocksInTheRecipeBook() throws IOException, URISyntaxException {
		Path recipes = folder("recipe");
		Path unlocks = folder("advancement/recipes");
		assertEquals(names(recipes), names(unlocks));
		assertFalse(names(recipes).isEmpty());
		for (String name : names(unlocks)) {
			JsonObject a = json(unlocks.resolve(name + ".json"));
			assertEquals("[\"blockflight:" + name + "\"]", a.getAsJsonObject("rewards").getAsJsonArray("recipes").toString());
			assertEquals("minecraft:recipes/root", a.get("parent").getAsString());
			JsonObject criteria = a.getAsJsonObject("criteria");
			// Any one of them is enough.
			JsonArray any = a.getAsJsonArray("requirements");
			assertEquals(1, any.size(), name);
			assertEquals(criteria.keySet(), any.get(0).getAsJsonArray().asList().stream().map(JsonElement::getAsString).collect(Collectors.toSet()), name);
			for (String item : unlockedBy(name)) {
				if (item.startsWith("blockflight:")) {
					assertNotNull(RecipeFilesTest.class.getResource("/assets/blockflight/items/" + item.substring("blockflight:".length()) + ".json"),
						name + ": there's no " + item);
				}
			}
		}
	}

	/** What unlocks a recipe is in it, unless it's something of ours that the result goes with, or what a whole drone starts with. */
	@Test
	void whatUnlocksARecipeHasToDoWithIt() throws IOException, URISyntaxException {
		Set<String> withADrone = Set.of("goggles", "radio");
		for (String name : names(folder("recipe"))) {
			String recipe = Files.readString(folder("recipe").resolve(name + ".json"));
			for (String item : unlockedBy(name)) {
				if (item.startsWith("minecraft:") && !withADrone.contains(name)) {
					assertTrue(recipe.contains("\"" + item + "\""), name + " doesn't need " + item);
				}
			}
		}
	}

	private static Set<String> unlockedBy(String recipe) throws IOException, URISyntaxException {
		Set<String> items = new TreeSet<>();
		for (JsonElement e : json(folder("advancement/recipes").resolve(recipe + ".json")).getAsJsonObject("criteria").asMap().values()) {
			e.getAsJsonObject().getAsJsonObject("conditions").getAsJsonArray("items").get(0).getAsJsonObject().getAsJsonArray("items")
				.forEach(i -> items.add(i.getAsString()));
		}
		return items;
	}
}
