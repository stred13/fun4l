package com.fun4l.langrot_backend.phrase;

import java.util.List;

/**
 * A phrasal verb or collocation.
 *
 * @param key the words that a sentence must have, for example "make decision"
 * @param meaningVi a meaning in Vietnamese that the learner wrote, or null
 */
public record Phrase(long id, Kind kind, String text, String key, Source source, String meaningVi,
		List<Meaning> meanings) {

	public enum Kind {

		PHRASAL_VERB, COLLOCATION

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

}
