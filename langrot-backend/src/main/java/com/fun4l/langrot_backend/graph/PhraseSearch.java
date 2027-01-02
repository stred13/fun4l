package com.fun4l.langrot_backend.graph;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.text.Span;

/** Finds the sentences with a word, a phrasal verb or a collocation in any form. */
@Component
class PhraseSearch {

	private static final int MAX_WORDS = 6;

	/**
	 * How the words of a phrase stand in a sentence.
	 *
	 * @param maxGap how many other words may stand between two words of a phrase, as in "make a very important decision"
	 * @param articles words that do not count in a phrase, in German also "sich", which is "mich" in a sentence
	 * @param following word classes that only belong to a phrase when they follow the word before them, as in "give it up"
	 */
	private record Order(int maxGap, Set<String> articles, Set<String> following) {
	}

	private static final Map<String, Order> ORDERS = Map.of(
			Language.ENGLISH, new Order(4, Set.of("a", "an", "the"), Set.of("ADP", "PART")),
			// The verb is often at the end, as in "weil ich schon lange auf den Bus warte".
			Language.GERMAN, new Order(8, Set.of("der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem",
					"einer", "eines", "jemand", "jemanden", "jemandem", "jemandes", "etwas", "sich"), Set.of()));

	private final JdbcClient jdbc;

	PhraseSearch(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param label the base forms, for example "give up"
	 * @param sentences the places of the phrase in each sentence, the newest sentence first
	 */
	record Found(String language, String label, Map<Long, List<Span>> sentences) {

		static final Found NOTHING = new Found(null, "", Map.of());

	}

	/** A word of a sentence. The index counts words, not characters. */
	private record Token(int index, Span span, String lemma, String pos) {
	}

	@Transactional(readOnly = true)
	Found find(String words, String language) {
		Order order = ORDERS.get(language);
		// Each part of the phrase has one or more base forms: "left" can be "leave" or "left".
		List<Set<String>> parts = split(words, order).stream().map(word -> baseForms(word, language)).toList();
		String label = parts.stream().map(forms -> String.join("/", forms)).collect(Collectors.joining(" "));
		var sentences = new LinkedHashMap<Long, List<Span>>();
		tokens(parts, language).forEach((sentenceId, tokens) -> {
			List<Span> spans = places(order, parts, tokens);
			if (!spans.isEmpty()) {
				sentences.put(sentenceId, spans);
			}
		});
		return new Found(language, label, sentences);
	}

	private static List<String> split(String words, Order order) {
		List<String> all = Stream
			.of(Normalizer.normalize(words, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).split("[\\s\\x00]+"))
			.map(word -> word.replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", ""))
			.filter(word -> !word.isEmpty())
			.toList();
		List<String> withoutArticles = all.stream().filter(word -> !order.articles().contains(word)).toList();
		List<String> parts = withoutArticles.isEmpty() ? all : withoutArticles;
		if (parts.isEmpty() || parts.size() > MAX_WORDS) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give a word, or a phrase of up to 6 words.");
		}
		return parts;
	}

	private Set<String> baseForms(String word, String language) {
		var forms = new TreeSet<>(jdbc.sql("""
				SELECT DISTINCT lower(lemma) FROM sentence_word
				WHERE language = :language AND f_unaccent(lower(form)) = f_unaccent(:word)
				UNION SELECT lower(lemma) FROM sentence_word WHERE language = :language AND lower(lemma) = :word
				""").param("word", word).param("language", language).query(String.class).list());
		return forms.isEmpty() ? Set.of(word) : forms;
	}

	/** The words that belong to any part, for every sentence that has all parts. */
	private Map<Long, List<Token>> tokens(List<Set<String>> parts, String language) {
		var candidates = new ArrayList<String>();
		var query = new StringBuilder();
		for (int i = 0; i < parts.size(); i++) {
			candidates.add("SELECT sentence_id FROM sentence_word WHERE language = :language AND lower(lemma) IN (:part" + i + ")");
		}
		// Counting the words of a sentence is only needed to measure the distance in a phrase.
		String index = parts.size() == 1 ? "0" : "row_number() OVER (PARTITION BY w.sentence_id ORDER BY w.start_offset)";
		query.append("SELECT word.* FROM (SELECT w.*, ")
			.append(index)
			.append(" AS index FROM sentence_word w WHERE w.sentence_id IN (")
			.append(String.join(" INTERSECT ", candidates))
			.append("""
					)) AS word JOIN sentence s ON s.id = word.sentence_id
					WHERE lower(word.lemma) IN (:all)
					ORDER BY s.text_id DESC, s.position, s.id, word.start_offset
					""");
		var statement = jdbc.sql(query.toString())
			.param("language", language)
			.param("all", parts.stream().flatMap(Set::stream).collect(Collectors.toSet()));
		for (int i = 0; i < parts.size(); i++) {
			statement = statement.param("part" + i, parts.get(i));
		}
		var tokens = new LinkedHashMap<Long, List<Token>>();
		statement.query(row -> {
			tokens.computeIfAbsent(row.getLong("sentence_id"), id -> new ArrayList<>())
				.add(new Token(row.getInt("index"), new Span(row.getInt("start_offset"), row.getInt("end_offset")),
						row.getString("lemma").toLowerCase(Locale.ROOT), row.getString("pos")));
		});
		return tokens;
	}

	/** Every place where the sentence has the whole phrase, in the order of the sentence. */
	private static List<Span> places(Order order, List<Set<String>> parts, List<Token> tokens) {
		return tokens.stream()
			.filter(token -> parts.getFirst().contains(token.lemma()))
			.flatMap(token -> closest(order, parts, tokens, List.of(token)).stream())
			.map(Token::span)
			.distinct()
			.sorted(Comparator.comparingInt(Span::start))
			.toList();
	}

	/** Adds the other parts so that the words are as close together as possible. Empty if a part is missing. */
	private static List<Token> closest(Order order, List<Set<String>> parts, List<Token> tokens,
			List<Token> chosen) {
		if (chosen.size() == parts.size()) {
			return chosen;
		}
		Token previous = chosen.getLast();
		return tokens.stream()
			.filter(token -> parts.get(chosen.size()).contains(token.lemma()) && !chosen.contains(token))
			.filter(token -> Math.abs(token.index() - previous.index()) <= order.maxGap() + 1)
			.filter(token -> token.index() > previous.index() || !order.following().contains(token.pos()))
			.map(token -> closest(order, parts, tokens,
					Stream.concat(chosen.stream(), Stream.of(token)).toList()))
			.filter(match -> !match.isEmpty())
			.min(Comparator.comparingInt(PhraseSearch::length))
			.orElse(List.of());
	}

	private static int length(List<Token> match) {
		int length = 0;
		for (int i = 1; i < match.size(); i++) {
			length += Math.abs(match.get(i).index() - match.get(i - 1).index());
		}
		return length;
	}

}
