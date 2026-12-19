package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.ProjectFiles;
import com.vvvlg.fairtrade.core.RankMath.Facts;
import com.vvvlg.fairtrade.core.RankMath.Kind;
import com.vvvlg.fairtrade.core.RankMath.Need;
import com.vvvlg.fairtrade.core.RankMath.Rank;
import com.vvvlg.fairtrade.core.RankMath.Shop;
import com.vvvlg.fairtrade.core.RankMath.Standing;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The mod's own ranks, read from their files, and the rules they go by. */
class RankMathTest {
	private static final int HAMLET = 0;
	private static final int VILLAGE = 1;
	private static final int MARKET = 2;
	private static final int TOWN = 3;
	private static final int FALL = 3;
	private static final List<String> TRADES = List.of("minecraft:cleric", "minecraft:farmer", "minecraft:mason", "minecraft:librarian", "minecraft:butcher",
		"minecraft:armorer", "minecraft:fletcher", "minecraft:shepherd");

	private static final List<String> IDS = new ArrayList<>();
	private static final List<Rank> RANKS = new ArrayList<>();

	@BeforeAll
	static void read() throws IOException {
		Map<String, Rank> files = new java.util.HashMap<>();
		try (Stream<Path> paths = Files.list(ProjectFiles.of("src/main/resources/data/fairtrade/fairtrade/village_ranks"))) {
			for (Path path : paths.toList()) {
				JsonObject json = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
				files.put("fairtrade:" + path.getFileName().toString().replace(".json", ""), Rank.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
			}
		}

		files.entrySet().stream().sorted(Comparator.comparingInt(entry -> entry.getValue().order())).forEach(entry -> {
			IDS.add(entry.getKey());
			RANKS.add(entry.getValue());
		});
	}

	/** A village with this many grown-ups and a shop of these levels for each of the first trades. */
	private static Facts village(int adults, int... tiers) {
		return village(adults, true, 0, RankMath.NEVER, tiers);
	}

	private static Facts village(int adults, boolean lawsAndBoard, int prisoners, long quiet, int... tiers) {
		List<Shop> shops = new ArrayList<>();
		for (int i = 0; i < tiers.length; i++) {
			shops.add(new Shop(TRADES.get(i), tiers[i]));
		}

		return new Facts(adults, shops, lawsAndBoard, lawsAndBoard, prisoners, quiet);
	}

	private static final Facts A_TOWN = village(20, 3, 3, 3, 3, 2, 1, 1, 1);

	private static int reached(int held, Facts facts) {
		return RankMath.reached(RANKS, held, facts);
	}

	@Test
	void theLadderIsInOrderAndWritten() throws IOException {
		assertEquals(List.of("fairtrade:hamlet", "fairtrade:village", "fairtrade:market_village", "fairtrade:town"), IDS);
		for (String language : List.of("en_us", "ru_ru")) {
			Map<String, String> lang = new Gson().fromJson(Files.readString(ProjectFiles.of("src/main/resources/assets/fairtrade/lang/" + language + ".json"),
				StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() { }.getType());
			RANKS.forEach(rank -> assertTrue(lang.containsKey(rank.name()), language + " misses " + rank.name()));
			for (Kind kind : Kind.values()) {
				assertTrue(lang.containsKey("fairtrade.village.rank.need." + kind.name().toLowerCase(java.util.Locale.ROOT)), language + " misses " + kind);
			}
		}
	}

	@Test
	void whatEachRankTakes() {
		assertEquals(HAMLET, reached(-1, village(1)));
		assertEquals(HAMLET, reached(-1, village(0)));
		assertEquals(HAMLET, reached(-1, village(5, 1, 1, 1)));
		assertEquals(HAMLET, reached(-1, village(6, 1, 1)));
		assertEquals(VILLAGE, reached(-1, village(6, 1, 1, 1)));
		// A market village: shops, not stalls, and a church among them.
		assertEquals(VILLAGE, reached(-1, village(12, 1, 1, 1, 1, 1)));
		assertEquals(MARKET, reached(-1, village(12, 2, 2, 2, 2, 2)));
		assertEquals(VILLAGE, reached(-1, village(12, 1, 2, 2, 2, 2, 2)));
		assertEquals(TOWN, reached(-1, A_TOWN));
		assertEquals(MARKET, reached(-1, village(19, 3, 3, 3, 3, 2, 1, 1, 1)));
		assertEquals(MARKET, reached(-1, village(20, 3, 3, 3, 2, 2, 1, 1, 1)));
		assertEquals(MARKET, reached(-1, village(20, 3, 3, 3, 3, 2, 1, 1)));
		assertEquals(MARKET, reached(-1, village(20, false, 0, RankMath.NEVER, 3, 3, 3, 3, 2, 1, 1, 1)));
	}

	@Test
	void whatEachRankGives() {
		assertEquals(RankMath.Perks.NONE, RANKS.get(HAMLET).perks());
		assertEquals(new RankMath.Perks(1.5, 0, false, ""), RANKS.get(VILLAGE).perks());
		assertEquals(new RankMath.Perks(1.5, 2, true, ""), RANKS.get(MARKET).perks());
		assertEquals(new RankMath.Perks(1.5, 2, true, "fairtrade:town"), RANKS.get(TOWN).perks());
		assertTrue(Files.exists(ProjectFiles.of("src/main/resources/data/fairtrade/fairtrade/fairs/town.json")));
		for (Rank rank : RANKS) {
			for (String advancement : List.of(rank.advancement(), rank.fallAdvancement())) {
				assertTrue(advancement.isEmpty() || Files.exists(ProjectFiles.of("src/main/resources/data/fairtrade/advancement/"
					+ advancement.replace("fairtrade:", "") + ".json")), rank.name() + " names an advancement that isn't there: " + advancement);
			}
		}
	}

	@Test
	void twoShopsOfOneTradeAreOneTrade() {
		List<Shop> bakers = List.of(new Shop("a", 1), new Shop("a", 2), new Shop("b", 3));
		assertEquals(HAMLET, reached(-1, new Facts(10, bakers, true, true, 0, RankMath.NEVER)));
	}

	@Test
	void aPrisonerKeepsItAVillage() {
		assertEquals(VILLAGE, reached(-1, village(20, true, 1, RankMath.NEVER, 3, 3, 3, 3, 2, 1, 1, 1)));
		assertEquals(VILLAGE, reached(TOWN, village(20, true, 1, RankMath.NEVER, 3, 3, 3, 3, 2, 1, 1, 1)));
	}

	@Test
	void aRallyKeepsItFromRisingNotFromStaying() {
		Facts lately = village(20, true, 0, 3L, 3, 3, 3, 3, 2, 1, 1, 1);
		assertEquals(MARKET, reached(MARKET, lately));
		assertEquals(TOWN, reached(TOWN, lately));
		assertEquals(TOWN, reached(MARKET, village(20, true, 0, 7L, 3, 3, 3, 3, 2, 1, 1, 1)));
	}

	@Test
	void theListTellsWhatIsThereAndWhatIsNot() {
		List<Need> needs = RankMath.needs(RANKS.get(TOWN), village(14, false, 0, 2L, 3, 3, 2, 1));
		assertEquals(List.of(Kind.ADULTS, Kind.PROFESSIONS, Kind.SHOPS, Kind.LAWS, Kind.BOARD, Kind.PRISONERS, Kind.QUIET_DAYS), needs.stream().map(Need::kind).toList());
		assertEquals(new Need(Kind.ADULTS, 14, 20, 0, "", false), needs.get(0));
		assertEquals(new Need(Kind.PROFESSIONS, 4, 8, 1, "", false), needs.get(1));
		assertEquals(new Need(Kind.SHOPS, 2, 4, 3, "", false), needs.get(2));
		assertTrue(needs.get(5).met());
		assertFalse(needs.get(6).met());
		// More than enough is shown as enough.
		assertEquals(new Need(Kind.ADULTS, 20, 20, 0, "", true), RankMath.needs(RANKS.get(TOWN), village(31)).get(0));
		// What a town lost: the lower ranks' needs too, each once, with the higher number.
		List<Need> missing = RankMath.missing(RANKS, TOWN, TOWN, village(5, true, 0, 0L, 3, 3, 3, 3, 2, 1, 1, 1));
		assertEquals(List.of(new Need(Kind.ADULTS, 5, 20, 0, "", false)), missing);
	}

	@Test
	void itRisesAtOnceAndFallsInDays() {
		Standing standing = RankMath.counted(IDS, Standing.NONE, VILLAGE, false, 10L, FALL);
		assertEquals(new Standing("fairtrade:village", 10L, 0, 10L, -1L, ""), standing);
		standing = RankMath.counted(IDS, standing, TOWN, false, 10L, FALL);
		assertEquals("fairtrade:town", standing.rank());

		// Three days to put it right, however often a day it is counted; on the fourth it falls by one rank.
		for (long day = 11L; day <= 13L; day++) {
			standing = RankMath.counted(IDS, standing, VILLAGE, false, day, FALL);
			standing = RankMath.counted(IDS, standing, VILLAGE, false, day, FALL);
			assertEquals("fairtrade:town", standing.rank(), "day " + day);
			assertEquals((int) (14L - day), RankMath.daysLeft(standing, FALL));
		}

		standing = RankMath.counted(IDS, standing, VILLAGE, false, 14L, FALL);
		assertEquals(new Standing("fairtrade:market_village", 14L, 1, 14L, -1L, "fairtrade:town"), standing);
		// And days again for the next rank.
		standing = RankMath.counted(IDS, standing, VILLAGE, false, 16L, FALL);
		standing = RankMath.counted(IDS, standing, VILLAGE, false, 17L, FALL);
		assertEquals("fairtrade:market_village", standing.rank());
		standing = RankMath.counted(IDS, standing, VILLAGE, false, 18L, FALL);
		assertEquals(new Standing("fairtrade:village", 18L, 0, 18L, -1L, "fairtrade:market_village"), standing);
		// It rises again, and nothing is left of the fall.
		assertEquals("", RankMath.counted(IDS, standing, MARKET, false, 19L, FALL).fell());
	}

	@Test
	void aShortDayIsForgiven() {
		Standing standing = new Standing("fairtrade:town", 0L, 0, 0L, -1L, "");
		standing = RankMath.counted(IDS, standing, HAMLET, false, 1L, FALL);
		standing = RankMath.counted(IDS, standing, HAMLET, false, 2L, FALL);
		assertEquals(2, standing.below());
		standing = RankMath.counted(IDS, standing, TOWN, false, 3L, FALL);
		assertEquals(0, standing.below());
		// Nobody came by for a month: one more day below, not thirty.
		standing = RankMath.counted(IDS, standing, HAMLET, false, 33L, FALL);
		assertEquals(new Standing("fairtrade:town", 0L, 1, 33L, -1L, ""), standing);
		assertEquals("fairtrade:market_village", RankMath.counted(IDS, standing, HAMLET, false, 34L, 0).rank());
	}

	@Test
	void unrestHoldsItBack() {
		Standing village = new Standing("fairtrade:village", 0L, 1, 4L, 4L, "");
		Standing held = RankMath.counted(IDS, village, TOWN, true, 5L, FALL);
		assertEquals(new Standing("fairtrade:village", 0L, 0, 5L, 4L, ""), held);
		assertEquals("fairtrade:town", RankMath.counted(IDS, held, TOWN, false, 5L, FALL).rank());
	}

	@Test
	void aRankTheDataPackTookAwayIsCountedAnew() {
		Standing gone = new Standing("other:capital", 3L, 0, 3L, 2L, "");
		assertEquals(new Standing("fairtrade:village", 9L, 0, 9L, 2L, ""), RankMath.counted(IDS, gone, VILLAGE, false, 9L, FALL));
	}

	@Test
	void quietDays() {
		assertEquals(RankMath.NEVER, Standing.NONE.quietDays(50L));
		assertEquals(3L, Standing.NONE.ralliedOn(47L).quietDays(50L));
		// The clock was set back.
		assertEquals(0L, Standing.NONE.ralliedOn(60L).quietDays(50L));
	}

	@Test
	void twoVillagesBecomeOne() {
		Standing town = new Standing("fairtrade:town", 3L, 0, 8L, 2L, "");
		Standing hamlet = new Standing("fairtrade:hamlet", 8L, 0, 8L, 7L, "");
		assertEquals(town.ralliedOn(7L), RankMath.merge(IDS, hamlet, town));
		assertEquals(town.ralliedOn(7L), RankMath.merge(IDS, town, hamlet));
		assertEquals(hamlet, RankMath.merge(IDS, Standing.NONE, hamlet));
	}

	@Test
	void theRankIsKept() {
		Standing standing = new Standing("fairtrade:town", 9L, 2, 11L, 3L, "fairtrade:market_village");
		assertEquals(standing, Standing.CODEC.parse(JsonOps.INSTANCE, Standing.CODEC.encodeStart(JsonOps.INSTANCE, standing).getOrThrow()).getOrThrow());
	}
}
