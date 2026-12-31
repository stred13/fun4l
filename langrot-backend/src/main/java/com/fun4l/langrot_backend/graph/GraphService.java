package com.fun4l.langrot_backend.graph;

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

	private final JdbcClient jdbc;

	GraphService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The first opened node is the start, which is always shown. The nodes that were opened first come first, so opening
	 * another one never pushes out a node that was already shown.
	 */
	Graph build(List<NodeId> opened, boolean hideBasic) {
		NodeId start = opened.getFirst();
		Set<NodeId> all = new LinkedHashSet<>(existing(opened, hideBasic, start));
		if (!all.contains(start)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no " + start + ".");
		}
		for (NodeId node : List.copyOf(all)) {
			all.addAll(node.type() == Type.SENTENCE ? rulesOf(node, hideBasic, start) : sentencesOf(node));
		}
		List<NodeId> shown = all.stream().limit(MAX_NODES).toList();
		Map<NodeId, Node> nodes = load(shown);
		return new Graph(shown.stream().map(nodes::get).filter(Objects::nonNull).toList(), links(shown),
				all.size() - shown.size());
	}

	private List<NodeId> existing(List<NodeId> ids, boolean hideBasic, NodeId start) {
		Map<NodeId, Node> found = load(ids);
		Set<String> basic = hideBasic ? Set.copyOf(basicRules()) : Set.of();
		return ids.stream()
			.filter(found::containsKey)
			.filter(id -> id.equals(start) || id.type() == Type.SENTENCE || !basic.contains(id.key()))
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

	private Map<NodeId, Node> load(Collection<NodeId> ids) {
		var nodes = new HashMap<NodeId, Node>();
		jdbc.sql("SELECT id, text_id, body FROM sentence WHERE id = ANY(:ids::bigint[])")
			.param("ids", array(ids, Type.SENTENCE))
			.query(row -> {
				var id = NodeId.sentence(row.getLong("id"));
				nodes.put(id, new Node(id.toString(), Type.SENTENCE, row.getString("body"), row.getLong("id"),
						row.getLong("text_id"), null));
			});
		jdbc.sql("SELECT id, name FROM grammar_rule WHERE id = ANY(:ids::text[])")
			.param("ids", array(ids, Type.RULE))
			.query(row -> {
				var id = NodeId.rule(row.getString("id"));
				nodes.put(id, new Node(id.toString(), Type.RULE, row.getString("name"), null, null, id.key()));
			});
		return nodes;
	}

	/** Every link between two shown nodes, also when neither of them was opened. */
	private List<Link> links(Collection<NodeId> shown) {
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
