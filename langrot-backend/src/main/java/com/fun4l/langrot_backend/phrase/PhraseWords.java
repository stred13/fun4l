package com.fun4l.langrot_backend.phrase;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fun4l.langrot_backend.analyzer.Analysis;

/** Finds the words of a phrase that a sentence must have. */
final class PhraseWords {

	private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}']+");

	/** Articles, and words that stand for any person or thing: "do one's best" is also "did my best". */
	private static final Set<String> LEFT_OUT = Set.of("a", "an", "the", "someone", "someone's", "somebody",
			"somebody's", "something", "one", "one's", "oneself", "my", "your", "his", "her", "its", "our", "their", "'s",
			"'");

	private PhraseWords() {
	}

	static String key(String text) {
		String plain = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replace('\u2019', '\'');
		return key(Stream.of(NOT_A_WORD.split(plain)));
	}

	static String key(Analysis analysis) {
		return key(analysis.sentences()
			.stream()
			.flatMap(sentence -> sentence.words().stream())
			.map(word -> word.lemma().replace('\u2019', '\'')));
	}

	private static String key(Stream<String> words) {
		List<String> all = words.map(word -> word.toLowerCase(Locale.ROOT)).filter(word -> !word.isEmpty()).toList();
		return all.stream().filter(word -> !LEFT_OUT.contains(word)).collect(Collectors.joining(" "));
	}

}
