package com.fun4l.langrot_backend.phrase;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.fun4l.langrot_backend.analyzer.Analysis;
import com.fun4l.langrot_backend.analyzer.AnalyzerClient;
import com.fun4l.langrot_backend.analyzer.AnalyzerException;
import com.fun4l.langrot_backend.phrase.Phrase.Kind;
import com.fun4l.langrot_backend.phrase.Phrase.Meaning;
import com.fun4l.langrot_backend.phrase.Phrase.Source;
import com.fun4l.langrot_backend.text.Sentence;
import com.fun4l.langrot_backend.text.Span;

/**
 * Finds the phrases of a sentence whenever it is shown. Nothing is stored, so a new phrase is found in all texts at once.
 */
@Component
public class PhraseFinder {

	/** They show which words belong to a verb. */
	private static final Set<String> PARTICLE_RULES = Set.of("phrasal-verb", "de-separable-verb", "de-verb-preposition");

	/** The id of words that are no known phrase. */
	private static final long UNKNOWN = 0;

	private final JdbcClient jdbc;

	private final AnalyzerClient analyzer;

	/** All phrases of a language in memory. Empty after a change. */
	private final Map<String, PhraseMatcher> matchers = new HashMap<>();

	PhraseFinder(JdbcClient jdbc, AnalyzerClient analyzer) {
		this.jdbc = jdbc;
		this.analyzer = analyzer;
	}

	/** @param matches one list of spans for each place, because the words may be separated */
	public record View(long id, String text, Kind kind, String meaningVi, List<Meaning> meanings,
			List<List<Span>> matches) {
	}

	public List<View> find(Sentence sentence) {
		return find(matcher(sentence.getLanguage()), sentence).stream().map(found -> {
			Phrase phrase = found.phrase();
			return new View(phrase.id(), phrase.text(), phrase.kind(), phrase.meaningVi(), phrase.meanings(),
					found.matches());
		}).toList();
	}

	/** The places of one phrase, unless it is only a part of a longer phrase there. */
	List<Span> places(Phrase phrase, Sentence sentence) {
		return places(phrase, find(matcher(sentence.getLanguage()), sentence));
	}

	/** The same for a sentence that is not saved as a text. The phrase can come from {@link #search}. */
	public List<Span> places(Phrase phrase, String text, List<Analysis.Word> words, List<List<Span>> particles) {
		PhraseMatcher matcher = phrase.id() == UNKNOWN ? new PhraseMatcher(phrase.language(), List.of(phrase))
				: matcher(phrase.language());
		return places(phrase, matcher.find(text, words.stream()
			.map(word -> new PhraseMatcher.Word(new Span(word.start(), word.end()), word.form(), word.lemma(), word.pos(),
					word.features()))
			.toList(), particles));
	}

	private static List<Span> places(Phrase phrase, List<PhraseMatcher.Found> all) {
		return all.stream()
			.filter(found -> found.phrase().id() == phrase.id())
			.flatMap(found -> found.matches().stream())
			.flatMap(List::stream)
			.distinct()
			.toList();
	}

	private static List<PhraseMatcher.Found> find(PhraseMatcher matcher, Sentence sentence) {
		var words = sentence.getWords()
			.stream()
			.map(word -> new PhraseMatcher.Word(new Span(word.getStartOffset(), word.getEndOffset()), word.getForm(),
					word.getLemma(), word.getPos(), word.getFeatures()))
			.toList();
		var particles = sentence.getRules()
			.stream()
			.filter(tag -> !tag.isRemoved() && PARTICLE_RULES.contains(tag.getRule().getId()))
			.flatMap(tag -> tag.getSpans().stream())
			.toList();
		return matcher.find(sentence.getBody(), words, particles);
	}

	/** The verbs and particles that the analyzer found, which {@link #places} needs. */
	public static List<List<Span>> particlesOf(Analysis.Sentence sentence) {
		return sentence.rules()
			.stream()
			.filter(rule -> PARTICLE_RULES.contains(rule.id()))
			.flatMap(rule -> rule.matches().stream())
			.toList();
	}

	/**
	 * The phrase that the learner typed, in any form. Words that are no known phrase can be searched too. Empty if there is
	 * no word to search.
	 */
	public Optional<Phrase> search(String language, String typed) {
		String plain = typed.strip().replaceAll("\\s+", " ");
		String key = PhraseWords.key(language, plain);
		return known(language, plain, key).or(() -> {
			String baseForms = baseForms(language, plain, key);
			return known(language, plain, baseForms)
				.or(() -> baseForms.isEmpty() ? Optional.empty() : Optional.of(new Phrase(UNKNOWN, language, Kind.COLLOCATION,
						plain, baseForms, Source.MINE, null, List.of())));
		});
	}

	private Optional<Phrase> known(String language, String text, String key) {
		return matcher(language).phrases()
			.filter(phrase -> phrase.text().equalsIgnoreCase(text) || phrase.key().equals(key))
			.findFirst();
	}

	private String baseForms(String language, String text, String otherwise) {
		try {
			return PhraseWords.key(language, analyzer.analyze(language, text));
		}
		catch (AnalyzerException e) {
			return otherwise;
		}
	}

	private synchronized PhraseMatcher matcher(String language) {
		return matchers.computeIfAbsent(language, key -> new PhraseMatcher(key, load(key)));
	}

	/** Call this after every change to the phrases has been saved. */
	synchronized void reload() {
		matchers.clear();
	}

	private List<Phrase> load(String language) {
		Map<Long, Phrase> phrases = new LinkedHashMap<>();
		jdbc.sql("""
				SELECT p.*, m.definition, m.example FROM phrase p JOIN phrase_meaning m ON m.phrase_id = p.id
				WHERE p.language = :language AND NOT p.hidden ORDER BY p.id, m.position
				""").param("language", language).query(row -> {
			long id = row.getLong("id");
			if (!phrases.containsKey(id)) {
				phrases.put(id, new Phrase(id, language, Kind.valueOf(row.getString("kind")), row.getString("text"),
						row.getString("match_key"), Source.valueOf(row.getString("source")), row.getString("meaning_vi"),
						new ArrayList<>()));
			}
			phrases.get(id).meanings().add(new Meaning(row.getString("definition"), row.getString("example")));
		});
		return List.copyOf(phrases.values());
	}

}
