package com.vvvlg.fairtrade.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A server's own list of words its players may not write. A word is found whatever its case and accents, inside other
 * words, with dots or dashes between its letters, spelled out with spaces, and with Latin letters for the Cyrillic ones
 * that look the same (and the other way round). It doesn't look across two whole words: "banana split" has no "nas".
 */
public final class WordFilter {
	/** Letters and digits that look alike, a Latin or a digit for the Cyrillic one. */
	private static final String LATIN = "abcehkmoptxy03";
	private static final String CYRILLIC = "авсенкмортхуоз";

	private WordFilter() {
	}

	public static boolean banned(String text, List<String> words) {
		if (words.isEmpty()) {
			return false;
		}

		String folded = fold(text);
		return words.stream().map(WordFilter::fold).anyMatch(word -> !word.isEmpty() && folded.contains(word));
	}

	/** The words of a text one space apart, only their letters and digits, look-alikes as one; letters on their own in a row are one word. */
	static String fold(String text) {
		String plain = Normalizer.normalize(text, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
		List<String> words = new ArrayList<>();
		boolean spelled = false;
		for (String part : plain.split("[\\s\\p{Z}]+")) {
			StringBuilder word = new StringBuilder();
			part.codePoints().filter(Character::isLetterOrDigit).forEach(c -> {
				int like = LATIN.indexOf(c);
				word.appendCodePoint(like >= 0 ? CYRILLIC.charAt(like) : c);
			});
			if (word.isEmpty()) {
				continue;
			}

			boolean single = word.codePointCount(0, word.length()) == 1;
			if (single && spelled) {
				words.set(words.size() - 1, words.getLast() + word);
			} else {
				words.add(word.toString());
			}

			spelled = single;
		}

		return String.join(" ", words);
	}
}
