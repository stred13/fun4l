package com.fun4l.langrot_backend.analyzer;

import java.util.List;

/** The analyzer's response. The contract is in docs/SPEC.md, section 5. */
public record Analysis(List<Sentence> sentences) {

	public record Sentence(String text, List<Word> words) {
	}

	public record Word(int start, int end, String form, String lemma, String pos, String features) {
	}

}
