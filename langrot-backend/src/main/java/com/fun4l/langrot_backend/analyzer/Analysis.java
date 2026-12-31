package com.fun4l.langrot_backend.analyzer;

import java.util.List;

import com.fun4l.langrot_backend.text.Span;

/** The analyzer's response. The contract is in docs/SPEC.md, section 5. */
public record Analysis(List<Sentence> sentences) {

	public record Sentence(String text, List<Word> words, List<Rule> rules) {
	}

	public record Word(int start, int end, String form, String lemma, String pos, String features) {
	}

	public record Rule(String id, List<List<Span>> matches) {
	}

}
