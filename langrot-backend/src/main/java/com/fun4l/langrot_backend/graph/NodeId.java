package com.fun4l.langrot_backend.graph;

/** For example sentence-12, rule-passive or word-give up. */
record NodeId(Graph.Type type, String key) {

	private static final String SENTENCE = "sentence-";

	private static final String RULE = "rule-";

	private static final String WORD = "word-";

	static NodeId sentence(long id) {
		return new NodeId(Graph.Type.SENTENCE, String.valueOf(id));
	}

	static NodeId rule(String id) {
		return new NodeId(Graph.Type.RULE, id);
	}

	static NodeId word(String words) {
		return new NodeId(Graph.Type.WORD, words);
	}

	/** A word can only be the start of a graph, so it is never parsed. */
	static NodeId parse(String text) {
		return text.startsWith(SENTENCE) ? sentence(Long.parseLong(text.substring(SENTENCE.length())))
				: rule(text.substring(RULE.length()));
	}

	@Override
	public String toString() {
		return switch (type) {
			case SENTENCE -> SENTENCE;
			case RULE -> RULE;
			case WORD -> WORD;
		} + key;
	}

}
