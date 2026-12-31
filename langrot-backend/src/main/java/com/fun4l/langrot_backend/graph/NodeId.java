package com.fun4l.langrot_backend.graph;

/** For example sentence-12 or rule-passive. */
record NodeId(Graph.Type type, String key) {

	private static final String SENTENCE = "sentence-";

	private static final String RULE = "rule-";

	static NodeId sentence(long id) {
		return new NodeId(Graph.Type.SENTENCE, String.valueOf(id));
	}

	static NodeId rule(String id) {
		return new NodeId(Graph.Type.RULE, id);
	}

	static NodeId parse(String text) {
		return text.startsWith(SENTENCE) ? sentence(Long.parseLong(text.substring(SENTENCE.length())))
				: rule(text.substring(RULE.length()));
	}

	@Override
	public String toString() {
		return (type == Graph.Type.SENTENCE ? SENTENCE : RULE) + key;
	}

}
