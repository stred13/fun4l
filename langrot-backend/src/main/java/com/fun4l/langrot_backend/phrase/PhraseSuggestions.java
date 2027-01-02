package com.fun4l.langrot_backend.phrase;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.text.Span;

/**
 * Guesses new collocations: a verb with its noun, or an adjective with its noun, that stand together in the learner's
 * sentences more often than by chance.
 */
@Service
class PhraseSuggestions {

	private static final int MIN_COUNT = 3;

	/** How much more often than by chance, as a power of 2. */
	private static final double MIN_STRENGTH = 3;

	private static final int MAX_SUGGESTIONS = 20;

	private static final int MAX_EXAMPLES = 3;

	/** Words that may stand between a verb and its noun: "make a very good decision". */
	private static final Set<String> BETWEEN = Set.of("DET", "ADJ", "ADV", "PRON", "NUM");

	private static final int MAX_BETWEEN = 3;

	/** Too general to make a collocation. */
	private static final Set<String> GENERAL = Set.of("be", "thing", "lot", "bit", "kind", "sort", "other", "such", "same",
			"next", "last", "few", "many", "much", "more", "most", "several", "whole", "own", "ding", "sache", "ander", "andere", "viel", "viele",
			"wenig", "wenige", "ganz", "nächst", "nächster", "letzt", "letzter", "eigen", "erst", "erster", "mehrere", "beide",
			"solch", "solche", "haben", "sein", "werden");

	private final JdbcClient jdbc;

	PhraseSuggestions(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record Example(long sentenceId, long textId, String text, List<Span> spans) {
	}

	/** @param count the number of different sentences */
	record Suggestion(String text, int count, List<Example> examples) {
	}

	private record Word(String lemma, String pos, Span span) {
	}

	private record Place(long sentenceId, List<Span> spans) {
	}

	private static final Comparator<Span> BY_START = Comparator.comparingInt(Span::start);

	private record Body(long id, long textId, String body) {
	}

	private static class Counts {

		final Map<String, Integer> words = new HashMap<>();

		final Map<String, List<Place>> pairs = new HashMap<>();

		/** The pairs as the learner reads them. German nouns keep their capital letter. */
		final Map<String, String> texts = new HashMap<>();

		final boolean german;

		long total;

		Counts(String language) {
			german = language.equals(Language.GERMAN);
		}

		/** Each pair counts once in a sentence. */
		void add(long sentenceId, List<Word> sentence) {
			var found = new HashMap<String, Place>();
			for (int i = 0; i < sentence.size(); i++) {
				Word word = sentence.get(i);
				words.merge(word.lemma(), 1, Integer::sum);
				total++;
				int noun = nounOf(sentence, i);
				if (noun >= 0 && isUseful(word) && isUseful(sentence.get(noun))) {
					// The German base form of a verb stands at the end: "Entscheidung treffen".
					List<Word> words = german && word.pos().equals("VERB") ? List.of(sentence.get(noun), word)
							: List.of(word, sentence.get(noun));
					String pair = words.get(0).lemma() + " " + words.get(1).lemma();
					texts.putIfAbsent(pair, words.stream()
						.map(one -> german && one.pos().equals("NOUN") ? StringUtils.capitalize(one.lemma()) : one.lemma())
						.collect(Collectors.joining(" ")));
					found.putIfAbsent(pair, new Place(sentenceId, words.stream().map(Word::span).sorted(BY_START).toList()));
				}
			}
			found.forEach((pair, place) -> pairs.computeIfAbsent(pair, key -> new ArrayList<>()).add(place));
		}

		private int nounOf(List<Word> sentence, int first) {
			// "Dass sie eine Entscheidung trifft", "eine Entscheidung zu treffen"
			int before = first > 1 && sentence.get(first - 1).pos().equals("PART") ? first - 2 : first - 1;
			if (german && sentence.get(first).pos().equals("VERB") && before >= 0 && sentence.get(before).pos().equals("NOUN")
					&& sentence.get(first).span().start() <= sentence.get(before).span().end() + 4) {
				return before;
			}
			String pos = sentence.get(first).pos();
			int between = pos.equals("VERB") ? MAX_BETWEEN : 0;
			if (!pos.equals("VERB") && !pos.equals("ADJ")) {
				return -1;
			}
			for (int i = first + 1; i < sentence.size() && i <= first + 1 + between; i++) {
				// A mark between the words, such as a comma, separates them.
				if (sentence.get(i).span().start() > sentence.get(i - 1).span().end() + 1) {
					return -1;
				}
				if (sentence.get(i).pos().equals("NOUN")) {
					return i;
				}
				if (!BETWEEN.contains(sentence.get(i).pos())) {
					return -1;
				}
			}
			return -1;
		}

		private static boolean isUseful(Word word) {
			return word.lemma().length() > 1 && word.lemma().chars().allMatch(Character::isLetter)
					&& !GENERAL.contains(word.lemma());
		}

		double strength(String pair) {
			String[] parts = pair.split(" ");
			double expected = (double) words.get(parts[0]) * words.get(parts[1]) / total;
			return Math.log(pairs.get(pair).size() / expected) / Math.log(2);
		}

	}

	List<Suggestion> find(String language) {
		Counts counts = count(language);
		var known = new HashSet<>(jdbc.sql("""
				SELECT match_key FROM phrase WHERE language = :language
				UNION SELECT match_key FROM ignored_suggestion WHERE language = :language
				""")
			.param("language", language)
			.query(String.class)
			.list());
		List<String> best = counts.pairs.entrySet()
			.stream()
			.filter(pair -> pair.getValue().size() >= MIN_COUNT && !known.contains(pair.getKey()))
			.map(Map.Entry::getKey)
			.filter(pair -> counts.strength(pair) >= MIN_STRENGTH)
			.sorted(Comparator.comparingDouble((String pair) -> -counts.pairs.get(pair).size() * counts.strength(pair))
				.thenComparing(Comparator.naturalOrder()))
			.limit(MAX_SUGGESTIONS)
			.toList();
		return withExamples(best, counts);
	}

	/** Reads the words of all sentences, one sentence after the other. The same sentence in two texts counts once. */
	private Counts count(String language) {
		var counts = new Counts(language);
		var sentence = new ArrayList<Word>();
		long[] current = { -1 };
		jdbc.sql("""
				SELECT sentence_id, start_offset, end_offset, lower(lemma) AS lemma, pos FROM sentence_word
				WHERE sentence_id IN (SELECT min(id) FROM sentence WHERE language = :language GROUP BY md5(body))
				ORDER BY sentence_id, start_offset
				""").param("language", language).query(row -> {
			long id = row.getLong("sentence_id");
			if (id != current[0]) {
				counts.add(current[0], sentence);
				sentence.clear();
				current[0] = id;
			}
			sentence.add(new Word(row.getString("lemma"), row.getString("pos"),
					new Span(row.getInt("start_offset"), row.getInt("end_offset"))));
		});
		counts.add(current[0], sentence);
		return counts;
	}

	private List<Suggestion> withExamples(List<String> pairs, Counts counts) {
		Map<String, List<Place>> places = counts.pairs;
		if (pairs.isEmpty()) {
			return List.of();
		}
		var ids = pairs.stream()
			.flatMap(pair -> places.get(pair).stream().limit(MAX_EXAMPLES))
			.map(Place::sentenceId)
			.collect(Collectors.toSet());
		var bodies = jdbc.sql("SELECT id, text_id, body FROM sentence WHERE id IN (:ids)")
			.param("ids", ids)
			.query(Body.class)
			.list()
			.stream()
			.collect(Collectors.toMap(Body::id, body -> body));
		return pairs.stream()
			.map(pair -> new Suggestion(counts.texts.get(pair), places.get(pair).size(),
					places.get(pair)
						.stream()
						.limit(MAX_EXAMPLES)
						.filter(place -> bodies.containsKey(place.sentenceId()))
						.map(place -> new Example(place.sentenceId(), bodies.get(place.sentenceId()).textId(),
								bodies.get(place.sentenceId()).body(), place.spans()))
						.toList()))
			.toList();
	}

	void ignore(String language, String text) {
		jdbc.sql("INSERT INTO ignored_suggestion (language, match_key) VALUES (:language, :key) ON CONFLICT DO NOTHING")
			.param("language", language)
			.param("key", PhraseWords.key(language, text))
			.update();
	}

}
