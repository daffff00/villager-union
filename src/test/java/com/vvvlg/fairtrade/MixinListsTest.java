package com.vvvlg.fairtrade;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

/** 1.21.1 has mixin lists of its own: a mixin of the shared code left out of them would be missing there without a word. */
class MixinListsTest {
	/** Drawn another way on 1.21.1: no render states, and the trading screen through the loaders' events (TradeOverlay). */
	private static final Set<String> CLIENT_OTHERWISE = Set.of("BellRenderStateMixin", "MerchantScreenMixin", "ScreenAccessor", "VillagerRenderStateMixin",
		"VillagerRendererMixin");

	private static Set<String> list(String path, String side) throws IOException {
		Set<String> names = new TreeSet<>();
		JsonParser.parseString(Files.readString(ProjectFiles.of(path))).getAsJsonObject().getAsJsonArray(side).forEach(name -> names.add(name.getAsString()));
		return names;
	}

	@Test
	void theOldVersionHasEverySharedMixin() throws IOException {
		Set<String> missing = list("src/main/resources/fairtrade.mixins.json", "mixins");
		missing.removeAll(list("versions/1.21.1/src/main/resources/fairtrade.mixins.json", "mixins"));
		assertEquals(Set.of(), missing);

		missing = list("src/client/resources/fairtrade.client.mixins.json", "client");
		missing.removeAll(list("versions/1.21.1/src/client/resources/fairtrade.client.mixins.json", "client"));
		assertEquals(CLIENT_OTHERWISE, missing);
	}
}
