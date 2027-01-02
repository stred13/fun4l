package com.fun4l.langrot_backend.phrase;

import java.util.List;

import com.fun4l.langrot_backend.Language;

/**
 * A phrasal verb, a separable verb, a verb with its preposition, or a collocation.
 *
 * @param key the words that a sentence must have, for example "make decision"
 * @param meaningVi a meaning in Vietnamese that the learner wrote, or null
 */
public record Phrase(long id, String language, Kind kind, String text, String key, Source source, String meaningVi,
		List<Meaning> meanings) {

	public enum Kind {

		PHRASAL_VERB(Language.ENGLISH), SEPARABLE_VERB(Language.GERMAN), VERB_PREPOSITION(Language.GERMAN), COLLOCATION(null);

		/** Null if every language has this kind. */
		private final String language;

		Kind(String language) {
			this.language = language;
		}

		boolean isOf(String other) {
			return language == null || language.equals(other);
		}

	}

	/** MINE are the phrases that the learner added. */
	public enum Source {

		WIKTIONARY, APP, MINE

	}

	public record Meaning(String definition, String example) {
	}

	public List<String> words() {
		return List.of(key.split(" "));
	}

	/** The words to look up before the order is checked. In German, "auf" may also be a "darauf" and "in" an "im". */
	public List<String> lookupWords() {
		return language.equals(Language.GERMAN) ? GermanSentence.withoutPrepositions(words()) : words();
	}

}
