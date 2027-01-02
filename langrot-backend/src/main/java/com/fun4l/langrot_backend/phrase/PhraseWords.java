package com.fun4l.langrot_backend.phrase;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.analyzer.Analysis;

/** Finds the words of a phrase that a sentence must have. */
final class PhraseWords {

	private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}']+");

	/** Articles, and words that stand for any person or thing: "do one's best" is also "did my best". */
	private static final Map<String, Set<String>> LEFT_OUT = Map.of(
			Language.ENGLISH, Set.of("a", "an", "the", "someone", "someone's", "somebody", "somebody's", "something", "one",
					"one's", "oneself", "my", "your", "his", "her", "its", "our", "their", "'s", "'"),
			Language.GERMAN, Set.of("der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "einer", "eines",
					"jemand", "jemanden", "jemandem", "jemandes", "etwas", "sich", "sein", "seine", "seinen", "seinem",
					"seiner", "seines"));

	/** "Einer Meinung sein" ends with the verb, and "sein Wort halten" starts with a word for any person. */
	private static final String TO_BE = "sein";

	private PhraseWords() {
	}

	static boolean endsWithPreposition(String key) {
		List<String> words = List.of(key.split(" "));
		return GermanSentence.verbOf(words) < words.size() - 1;
	}

	static String key(String language, String text) {
		String plain = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replace('\u2019', '\'');
		return key(language, Stream.of(NOT_A_WORD.split(plain)));
	}

	static String key(String language, Analysis analysis) {
		return key(language, analysis.sentences()
			.stream()
			.flatMap(sentence -> sentence.words().stream())
			.map(word -> word.lemma().replace('\u2019', '\''))
			// Both words of "steht auf" have the base form "aufstehen".
			.distinct());
	}

	private static String key(String language, Stream<String> words) {
		List<String> all = words.map(word -> word.toLowerCase(Locale.ROOT)).filter(word -> !word.isEmpty()).toList();
		List<String> key = all.stream().filter(word -> !LEFT_OUT.get(language).contains(word)).collect(Collectors.toList());
		if (language.equals(Language.GERMAN)) {
			if (all.size() > 1 && all.getLast().equals(TO_BE)) {
				key.add(TO_BE);
			}
		}
		return String.join(" ", key);
	}

}
