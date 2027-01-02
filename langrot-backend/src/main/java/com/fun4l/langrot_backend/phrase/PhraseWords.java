package com.fun4l.langrot_backend.phrase;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.fun4l.langrot_backend.analyzer.Analysis;

/** Finds the words of a phrase that a sentence must have. */
final class PhraseWords {

	private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}']+");

	private PhraseWords() {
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
		return String.join(" ", PhraseLanguage.of(language).keyWords(all));
	}

}
