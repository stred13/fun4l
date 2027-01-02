package com.fun4l.langrot_backend.graph;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.graph.Graph.Link;
import com.fun4l.langrot_backend.graph.Graph.Node;
import com.fun4l.langrot_backend.graph.Graph.Type;

/** Builds the graph from the rules on the sentences. */
@Service
@Transactional(readOnly = true)
public class GraphService {

	/** More nodes than this cannot be read on a screen. */
	static final int MAX_NODES = 50;

	/** The learner chooses the number of sentences in the overview, up to what a browser can draw. */
	static final int MAX_SENTENCES = 500;

	private final JdbcClient jdbc;

	GraphService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The first opened node is the start, which is always shown. The nodes that were opened first come first, so opening
	 * another one never pushes out a node that was already shown.
	 */
	Graph build(List<NodeId> opened, boolean hideBasic) {
		return build(opened.getFirst(), PhraseSearch.Found.NOTHING, opened, hideBasic);
	}

	/** Starts from a word or phrase, which is linked to every sentence that has it. */
	Graph build(PhraseSearch.Found phrase, List<NodeId> others, boolean hideBasic) {
		NodeId start = NodeId.word(phrase.label());
		var opened = new ArrayList<NodeId>();
		opened.add(start);
		opened.addAll(others);
		return build(start, phrase, opened, hideBasic);
	}

	/**
	 * The rules, and the newest sentences that use at least one of them. Without rules, the newest of all sentences of the
	 * language. With rules, they decide the language, so that a link to them always works.
	 */
	Graph overview(String language, List<String> ruleIds, int limit) {
		List<NodeId> rules = ruleIds.stream().distinct().map(NodeId::rule).toList();
		String condition = rules.isEmpty() ? "WHERE s.language = :language" : """
				WHERE EXISTS (SELECT 1 FROM sentence_rule tag
					WHERE tag.sentence_id = s.id AND tag.rule_id = ANY(:rules::text[]) AND NOT tag.removed)
				""";
		var sentences = jdbc.sql("SELECT s.id FROM sentence s " + condition + " ORDER BY s.text_id DESC, s.position LIMIT :limit")
			.param("limit", limit);
		var count = jdbc.sql("SELECT count(*) FROM sentence s " + condition);
		if (rules.isEmpty()) {
			sentences = sentences.param("language", language);
			count = count.param("language", language);
		}
		else {
			sentences = sentences.param("rules", array(rules, Type.RULE));
			count = count.param("rules", array(rules, Type.RULE));
		}
		var shown = new ArrayList<>(rules);
		sentences.query(Long.class).list().stream().map(NodeId::sentence).forEach(shown::add);
		Map<NodeId, Node> nodes = load(shown, PhraseSearch.Found.NOTHING);
		String shownLanguage = rules.stream()
			.filter(nodes::containsKey)
			.findFirst()
			.map(this::languageOf)
			.orElse(language);
		return new Graph(shownLanguage, shown.stream().map(nodes::get).filter(Objects::nonNull).toList(), ruleLinks(shown),
				count.query(Integer.class).single() - (shown.size() - rules.size()));
	}

	private Graph build(NodeId start, PhraseSearch.Found phrase, List<NodeId> opened, boolean hideBasic) {
		Set<NodeId> all = new LinkedHashSet<>(existing(opened, hideBasic, start, phrase));
		if (!all.contains(start)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no " + start + ".");
		}
		for (NodeId node : List.copyOf(all)) {
			all.addAll(switch (node.type()) {
				case SENTENCE -> rulesOf(node, hideBasic, start);
				case RULE -> sentencesOf(node);
				case WORD -> phrase.sentences().keySet().stream().map(NodeId::sentence).toList();
			});
		}
		List<NodeId> shown = all.stream().limit(MAX_NODES).toList();
		Map<NodeId, Node> nodes = load(shown, phrase);
		var links = new ArrayList<>(ruleLinks(shown));
		shown.stream()
			.filter(id -> id.type() == Type.SENTENCE && phrase.sentences().containsKey(Long.valueOf(id.key())))
			.forEach(id -> links.add(new Link(id.toString(), start.toString())));
		return new Graph(start.type() == Type.WORD ? phrase.language() : languageOf(start),
				shown.stream().map(nodes::get).filter(Objects::nonNull).toList(), links, all.size() - shown.size());
	}

	/** The language of a sentence or rule that exists. */
	private String languageOf(NodeId node) {
		return node.type() == Type.SENTENCE
				? jdbc.sql("SELECT language FROM sentence WHERE id = :id")
					.param("id", Long.valueOf(node.key()))
					.query(String.class)
					.single()
				: jdbc.sql("SELECT language FROM grammar_rule WHERE id = :id")
					.param("id", node.key())
					.query(String.class)
					.single();
	}

	private List<NodeId> existing(List<NodeId> ids, boolean hideBasic, NodeId start, PhraseSearch.Found phrase) {
		Map<NodeId, Node> found = load(ids, phrase);
		Set<String> basic = hideBasic ? Set.copyOf(basicRules()) : Set.of();
		return ids.stream()
			.filter(found::containsKey)
			.filter(id -> id.equals(start) || id.type() != Type.RULE || !basic.contains(id.key()))
			.toList();
	}

	private List<String> basicRules() {
		return jdbc.sql("SELECT id FROM grammar_rule WHERE basic").query(String.class).list();
	}

	private List<NodeId> rulesOf(NodeId sentence, boolean hideBasic, NodeId start) {
		return jdbc.sql("""
				SELECT r.id FROM sentence_rule tag JOIN grammar_rule r ON r.id = tag.rule_id
				WHERE tag.sentence_id = :id AND NOT tag.removed AND (NOT :hideBasic OR NOT r.basic OR r.id = :start)
				ORDER BY r.basic, r.name
				""")
			.param("id", Long.valueOf(sentence.key()))
			.param("hideBasic", hideBasic)
			.param("start", start.type() == Type.RULE ? start.key() : "")
			.query(String.class)
			.list()
			.stream()
			.map(NodeId::rule)
			.toList();
	}

	/** The newest sentences come first, so the oldest are hidden first. */
	private List<NodeId> sentencesOf(NodeId rule) {
		return jdbc.sql("""
				SELECT s.id FROM sentence_rule tag JOIN sentence s ON s.id = tag.sentence_id
				WHERE tag.rule_id = :id AND NOT tag.removed
				ORDER BY s.text_id DESC, s.position
				""").param("id", rule.key()).query(Long.class).list().stream().map(NodeId::sentence).toList();
	}

	private Map<NodeId, Node> load(Collection<NodeId> ids, PhraseSearch.Found phrase) {
		var nodes = new HashMap<NodeId, Node>();
		ids.stream()
			.filter(id -> id.type() == Type.WORD)
			.forEach(id -> nodes.put(id, new Node(id.toString(), Type.WORD, id.key(), null, null, null, List.of())));
		jdbc.sql("SELECT id, text_id, body FROM sentence WHERE id = ANY(:ids::bigint[])")
			.param("ids", array(ids, Type.SENTENCE))
			.query(row -> {
				var id = NodeId.sentence(row.getLong("id"));
				nodes.put(id, new Node(id.toString(), Type.SENTENCE, row.getString("body"), row.getLong("id"),
						row.getLong("text_id"), null, phrase.sentences().getOrDefault(row.getLong("id"), List.of())));
			});
		jdbc.sql("SELECT id, name FROM grammar_rule WHERE id = ANY(:ids::text[])")
			.param("ids", array(ids, Type.RULE))
			.query(row -> {
				var id = NodeId.rule(row.getString("id"));
				nodes.put(id, new Node(id.toString(), Type.RULE, row.getString("name"), null, null, id.key(), List.of()));
			});
		return nodes;
	}

	/** Every link between a shown sentence and a shown rule, also when neither of them was opened. */
	private List<Link> ruleLinks(Collection<NodeId> shown) {
		return jdbc.sql("""
				SELECT sentence_id, rule_id FROM sentence_rule
				WHERE sentence_id = ANY(:sentences::bigint[]) AND rule_id = ANY(:rules::text[]) AND NOT removed
				ORDER BY sentence_id, rule_id
				""")
			.param("sentences", array(shown, Type.SENTENCE))
			.param("rules", array(shown, Type.RULE))
			.query((row, i) -> new Link(NodeId.sentence(row.getLong(1)).toString(),
					NodeId.rule(row.getString(2)).toString()))
			.list();
	}

	/** A PostgreSQL array as text. Quotes keep unusual ids in one piece. */
	private static String array(Collection<NodeId> ids, Type type) {
		return ids.stream()
			.filter(id -> id.type() == type)
			.map(id -> '"' + id.key().replace("\\", "\\\\").replace("\"", "\\\"") + '"')
			.collect(Collectors.joining(",", "{", "}"));
	}

}
