package com.fun4l.langrot_backend.graph;

import java.util.List;

import com.fun4l.langrot_backend.text.Span;

/**
 * Sentences, the rules they use, and at most one word or phrase that was searched for.
 *
 * @param language all sentences and rules are in this language
 * @param hidden how many more nodes belong to this graph but are not in the list
 */
public record Graph(String language, List<Node> nodes, List<Link> links, int hidden) {

	public enum Type {

		SENTENCE, RULE, WORD

	}

	/**
	 * The id is unique in the graph. Only a sentence has a sentence and text id, and only a rule has a rule id.
	 *
	 * @param highlights the places of the searched word in a sentence
	 */
	public record Node(String id, Type type, String label, Long sentenceId, Long textId, String ruleId,
			List<Span> highlights) {
	}

	/** Both ends are node ids. The target is a rule or a word in the sentence. */
	public record Link(String sentence, String target) {
	}

}
