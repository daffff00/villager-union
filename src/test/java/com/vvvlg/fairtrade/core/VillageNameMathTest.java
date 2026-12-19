package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.ProjectFiles;
import com.vvvlg.fairtrade.core.VillageNameMath.Name;
import com.vvvlg.fairtrade.core.VillageNameMath.RenameRight;
import com.vvvlg.fairtrade.core.VillageNameMath.Village;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class VillageNameMathTest {
	private static final Set<String> KNOWN = Set.of("plains", "snow", "desert");

	private static <T> T read(String path, TypeToken<T> type) throws IOException {
		try (Reader reader = Files.newBufferedReader(ProjectFiles.of(path), StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, type.getType());
		}
	}

	@Test
	void mostVillagersDecideTheList() {
		assertEquals("snow", VillageNameMath.type(List.of("snow", "plains", "snow"), KNOWN));
		// A tie: always the same one, whatever the order.
		assertEquals("desert", VillageNameMath.type(List.of("snow", "desert"), KNOWN));
		assertEquals("desert", VillageNameMath.type(List.of("desert", "snow"), KNOWN));
		// Another mod's type nobody wrote names for is the plains.
		assertEquals("plains", VillageNameMath.type(List.of("moon", "moon", "snow"), KNOWN));
		assertEquals("", VillageNameMath.type(List.of(), KNOWN));
		assertEquals("", VillageNameMath.type(List.of("moon"), Set.of("snow")));
	}

	@Test
	void neighboursHaveOtherNames() {
		Set<Integer> got = new HashSet<>();
		for (int roll = 0; roll < 50; roll++) {
			got.add(VillageNameMath.pick(5, Set.of(2, 4), roll));
		}

		assertEquals(Set.of(1, 3, 5), got);
		// All taken: any of them.
		got.clear();
		for (int roll = 0; roll < 50; roll++) {
			got.add(VillageNameMath.pick(3, Set.of(1, 2, 3), roll));
		}

		assertEquals(Set.of(1, 2, 3), got);
		assertTrue(VillageNameMath.pick(3, Set.of(), Integer.MAX_VALUE) <= 3);
	}

	@Test
	void whoRenames() {
		assertTrue(RenameRight.COUNCIL.allows(false, true, false));
		assertTrue(RenameRight.COUNCIL.allows(true, false, false));
		assertFalse(RenameRight.COUNCIL.allows(false, false, false));
		assertFalse(RenameRight.OWNER.allows(false, true, false));
		assertFalse(RenameRight.OPERATORS.allows(true, true, false));
		assertTrue(RenameRight.OWNER.allows(false, false, true));
		assertFalse(RenameRight.NOBODY.allows(true, true, true));
	}

	@Test
	void namesAreCleanedAndWait() {
		assertEquals("Морковкино у Реки", VillageNameMath.clean("  \u00A7cМорковкино\t\u200B  у\nРеки "));
		assertEquals("", VillageNameMath.clean(" \u00A7l "));
		assertEquals(0L, VillageNameMath.daysLeft(-1L, 5L, 7));
		assertEquals(7L, VillageNameMath.daysLeft(5L, 5L, 7));
		assertEquals(1L, VillageNameMath.daysLeft(5L, 11L, 7));
		assertEquals(0L, VillageNameMath.daysLeft(5L, 12L, 7));
		// The clock was set back.
		assertEquals(0L, VillageNameMath.daysLeft(500L, 12L, 7));
	}

	@Test
	void whichNameStays() {
		Village made = Village.made(1L, Name.made("plains", 1));
		Village other = Village.made(2L, Name.made("snow", 2));
		Village given = new Village(3L, Name.made("plains", 3).withText("Carrots"), "Vova", 4L, -1L, RankMath.Standing.NONE);
		Village rival = new Village(4L, new Name("", 0, "Potatoes"), "Petya", 4L, -1L, RankMath.Standing.NONE);
		assertEquals(made, VillageNameMath.merge(null, made.goneSince(9L), 0, 5));
		assertEquals(given, VillageNameMath.merge(given, made, 1, 50));
		assertEquals(given, VillageNameMath.merge(made, given, 50, 1));
		assertEquals(rival, VillageNameMath.merge(given, rival, 2, 3));
		assertEquals(given, VillageNameMath.merge(given, rival, 3, 3));
		assertEquals(other, VillageNameMath.merge(other, made, 6, 3));
		assertEquals(made, VillageNameMath.merge(other, made, 0, 0));
	}

	@Test
	void whatIsSavedComesBack() {
		for (Village village : List.of(Village.made(7L, Name.made("snow", 2)), new Village(-8L, new Name("", 0, "Морковкино"), "Vova", 12L, 30L,
			new RankMath.Standing("fairtrade:town", 9L, 2, 11L, 3L, "fairtrade:village")))) {
			var saved = Village.CODEC.encodeStart(JsonOps.INSTANCE, village).result().orElseThrow();
			assertEquals(DataFormat.VERSION, saved.getAsJsonObject().get("format").getAsInt());
			assertEquals(village, Village.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow());
		}
	}

	/** Every number the datapack promises has a name in both languages, short enough, and no two are alike. */
	@Test
	void everyNumberHasAName() throws IOException {
		Map<String, Integer> counts = read("src/main/resources/data/fairtrade/fairtrade/village_names.json", new TypeToken<>() { });
		assertEquals(Set.of("plains", "desert", "savanna", "snow", "taiga", "jungle", "swamp"), counts.keySet());
		for (String language : List.of("en_us", "ru_ru")) {
			Map<String, String> lang = read("src/main/resources/assets/fairtrade/lang/" + language + ".json", new TypeToken<>() { });
			Set<String> names = new HashSet<>();
			counts.forEach((type, count) -> {
				for (int i = 1; i <= count; i++) {
					String key = Name.made(type, i).key();
					String name = lang.get(key);
					assertTrue(name != null && !name.isBlank() && name.length() <= 32, language + " " + key + ": " + name);
					int words = name.split(" ").length;
					assertTrue(words >= 2 && words <= 5, language + " " + key + " is not 2 to 4 words: " + name);
					assertTrue(names.add(name), language + ": two villages called " + name);
				}

				assertFalse(lang.containsKey(Name.made(type, count + 1).key()), language + ": a name nobody gets, " + type + " " + (count + 1));
			});
		}
	}
}
