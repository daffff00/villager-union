package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class WordFilterTest {
	private static final List<String> WORDS = List.of("редис", "Turnip", "old cabbage");

	@Test
	void findsTheWordHoweverWritten() {
		for (String name : List.of("Редис", "Старый РЕДИСкин Брод", "р.е.д.и.с", "Р е д и с у Реки", "p e д и c", "Рeдиc", "ре-дис", "Реди\u0301с",
			"turnip", "Great Turnipton", "ТurniР", "Old  Cabbage Hill")) {
			assertTrue(WordFilter.banned(name, WORDS), name);
		}
	}

	@Test
	void leavesOtherNamesAlone() {
		for (String name : List.of("Старая Ольховка", "Сахаре Дисковый Мост", "Tur Nip", "Cabbage Hill", "Редкий Лис", "")) {
			assertFalse(WordFilter.banned(name, WORDS), name);
		}
	}

	@Test
	void anEmptyListBansNothing() {
		assertFalse(WordFilter.banned("Редис", List.of()));
		// Nothing but signs would be found in every name.
		assertFalse(WordFilter.banned("Редис", List.of("", " ", "***")));
	}
}
