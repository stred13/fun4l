package com.fun4l.langrot_backend.graph;

import java.util.List;

/**
 * Sentences and rules, and which sentence uses which rule.
 *
 * @param hidden how many more nodes belong to this graph but are not in the list
 */
public record Graph(List<Node> nodes, List<Link> links, int hidden) {

	public enum Type {

		SENTENCE, RULE

	}

	/** The id is unique in the graph. Only a sentence has a sentence and text id, and only a rule has a rule id. */
	public record Node(String id, Type type, String label, Long sentenceId, Long textId, String ruleId) {
	}

	/** Both ends are node ids. */
	public record Link(String sentence, String rule) {
	}

}
