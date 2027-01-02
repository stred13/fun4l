package com.fun4l.langrot_backend.phrase;

import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.analyzer.AnalyzerClient;
import com.fun4l.langrot_backend.phrase.Phrase.Kind;
import com.fun4l.langrot_backend.phrase.Phrase.Meaning;
import com.fun4l.langrot_backend.phrase.Phrase.Source;
import com.fun4l.langrot_backend.text.Sentence;
import com.fun4l.langrot_backend.text.SentenceRepository;
import com.fun4l.langrot_backend.text.Span;
import com.fun4l.langrot_backend.web.PageView;

@Service
class PhraseService {

	private static final int PAGE_SIZE = 20;

	private static final int MAX_WORDS = 6;

	private final JdbcClient jdbc;

	private final PhraseFinder finder;

	private final SentenceRepository sentences;

	private final AnalyzerClient analyzer;

	private final TransactionTemplate transaction;

	PhraseService(JdbcClient jdbc, PhraseFinder finder, SentenceRepository sentences, AnalyzerClient analyzer,
			TransactionTemplate transaction) {
		this.jdbc = jdbc;
		this.finder = finder;
		this.sentences = sentences;
		this.analyzer = analyzer;
		this.transaction = transaction;
	}

	record Example(long sentenceId, long textId, String text, String note, List<Span> spans) {
	}

	private record Row(long id, String language, String kind, String text, String matchKey, String source, String meaningVi) {
	}

	private record MeaningRow(long phraseId, String definition, String example) {
	}

	/** A filter that is null is not used. */
	PageView<Phrase> list(String language, Kind kind, Source source, String query, int page) {
		var filter = new HashMap<String, Object>();
		filter.put("language", language);
		filter.put("kind", kind == null ? null : kind.name());
		filter.put("source", source == null ? null : source.name());
		filter.put("query", query == null ? "" : query.strip());
		String from = """
				FROM phrase WHERE language = :language AND NOT hidden
				  AND (:kind::text IS NULL OR kind = :kind)
				  AND (:source::text IS NULL OR source = :source)
				  AND position(f_unaccent(lower(:query)) IN f_unaccent(lower(text || ' ' || coalesce(meaning_vi, '')))) > 0
				""";
		long total = jdbc.sql("SELECT count(*) " + from).params(filter).query(Long.class).single();
		List<Row> rows = jdbc.sql("SELECT * " + from + " ORDER BY lower(text), id LIMIT :limit OFFSET :offset")
			.params(filter)
			.param("limit", PAGE_SIZE)
			.param("offset", (long) page * PAGE_SIZE)
			.query(Row.class)
			.list();
		return new PageView<>(withMeanings(rows), page, pages(total), total);
	}

	private static int pages(long total) {
		return Math.toIntExact((total + PAGE_SIZE - 1) / PAGE_SIZE);
	}

	private List<Phrase> withMeanings(List<Row> rows) {
		if (rows.isEmpty()) {
			return List.of();
		}
		var meanings = jdbc
			.sql("SELECT phrase_id, definition, example FROM phrase_meaning WHERE phrase_id IN (:ids) ORDER BY position")
			.param("ids", rows.stream().map(Row::id).toList())
			.query(MeaningRow.class)
			.list()
			.stream()
			.collect(Collectors.groupingBy(MeaningRow::phraseId,
					Collectors.mapping(row -> new Meaning(row.definition(), row.example()), Collectors.toList())));
		return rows.stream()
			.map(row -> new Phrase(row.id(), row.language(), Kind.valueOf(row.kind()), row.text(), row.matchKey(),
					Source.valueOf(row.source()), row.meaningVi(), meanings.getOrDefault(row.id(), List.of())))
			.toList();
	}

	Phrase get(long id) {
		List<Row> rows = jdbc.sql("SELECT * FROM phrase WHERE id = :id AND NOT hidden")
			.param("id", id)
			.query(Row.class)
			.list();
		return withMeanings(rows).stream()
			.findFirst()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no phrase with id " + id + "."));
	}

	/** The analyzer gives the base forms, so that "made a decision" is found as "make a decision" too. */
	Phrase add(String language, Kind kind, String text, List<Meaning> meanings, String meaningVi) {
		if (!kind.isOf(language)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This language does not have this kind of phrase.");
		}
		// Alone, without a sentence, the analyzer does not see that "auf" belongs to "warten".
		boolean isBaseForm = kind == Kind.SEPARABLE_VERB || kind == Kind.VERB_PREPOSITION;
		String key = isBaseForm ? PhraseWords.key(language, text)
				: PhraseWords.key(language, analyzer.analyze(language, text));
		int words = key.isEmpty() ? 0 : key.split(" ").length;
		if (kind == Kind.SEPARABLE_VERB && words != 1) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Write the base form of the verb as one word, such as “aufstehen”.");
		}
		if (kind == Kind.VERB_PREPOSITION && (words != 2 || PhraseLanguage.of(language).mainWord(List.of(key.split(" "))) != 0)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Write the base form of the verb and its preposition, such as “warten auf”.");
		}
		if (kind != Kind.SEPARABLE_VERB && (words < 2 || words > MAX_WORDS)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Write a phrase of 2 to 6 words. Articles and words such as “someone” do not count.");
		}
		long id = transaction.execute(tx -> {
			Optional<Row> same = jdbc
				.sql("SELECT * FROM phrase WHERE language = :language AND match_key IN (:key, :typed) AND NOT hidden LIMIT 1")
				.param("language", language)
				.param("key", key)
				.param("typed", PhraseWords.key(language, text))
				.query(Row.class)
				.optional();
			same.ifPresent(row -> {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have “" + row.text() + "”.");
			});
			// A phrase that was deleted before comes back with the new content.
			long newId = jdbc.sql("""
					INSERT INTO phrase (language, kind, text, match_key, source, meaning_vi)
					VALUES (:language, :kind, :text, :key, 'MINE', :meaningVi)
					ON CONFLICT (language, match_key) DO UPDATE SET kind = excluded.kind, text = excluded.text,
					  source = excluded.source, meaning_vi = excluded.meaning_vi, hidden = false
					RETURNING id
					""")
				.param("language", language)
				.param("kind", kind.name())
				.param("text", text.strip().replaceAll("\\s+", " "))
				.param("key", key)
				.param("meaningVi", emptyToNull(meaningVi))
				.query(Long.class)
				.single();
			saveMeanings(newId, meanings);
			return newId;
		});
		finder.reload();
		return get(id);
	}

	/** Null leaves a field as it is. */
	Phrase edit(long id, List<Meaning> meanings, String meaningVi) {
		get(id);
		transaction.executeWithoutResult(tx -> {
			if (meaningVi != null) {
				jdbc.sql("UPDATE phrase SET meaning_vi = :meaning WHERE id = :id")
					.param("meaning", emptyToNull(meaningVi))
					.param("id", id)
					.update();
			}
			if (meanings != null) {
				saveMeanings(id, meanings);
			}
		});
		finder.reload();
		return get(id);
	}

	private void saveMeanings(long phraseId, List<Meaning> meanings) {
		jdbc.sql("DELETE FROM phrase_meaning WHERE phrase_id = :id").param("id", phraseId).update();
		IntStream.range(0, meanings.size())
			.forEach(i -> jdbc.sql("""
					INSERT INTO phrase_meaning (phrase_id, position, definition, example)
					VALUES (:id, :position, :definition, :example)
					""")
				.param("id", phraseId)
				.param("position", i)
				.param("definition", meanings.get(i).definition().strip())
				.param("example", meanings.get(i).example().strip())
				.update());
	}

	private static String emptyToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

	void delete(long id) {
		get(id);
		jdbc.sql("UPDATE phrase SET hidden = true WHERE id = :id").param("id", id).update();
		finder.reload();
	}

	/** The learner's sentences with this phrase, the newest text first. */
	@Transactional(readOnly = true)
	PageView<Example> sentences(long id, int page) {
		Phrase phrase = get(id);
		List<Example> all = sentences.findAllById(candidates(phrase))
			.stream()
			.sorted((a, b) -> a.getText().getId().equals(b.getText().getId())
					? Integer.compare(a.getPosition(), b.getPosition())
					: Long.compare(b.getText().getId(), a.getText().getId()))
			.map(sentence -> example(phrase, sentence))
			.filter(example -> !example.spans().isEmpty())
			.toList();
		List<Example> items = all.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).toList();
		return new PageView<>(items, page, pages(all.size()), all.size());
	}

	private Example example(Phrase phrase, Sentence sentence) {
		return new Example(sentence.getId(), sentence.getText().getId(), sentence.getBody(), sentence.getNote(),
				finder.places(phrase, sentence));
	}

	/** Sentences that have all words somewhere. The finder then looks at their order. */
	private List<Long> candidates(Phrase phrase) {
		List<String> words = phrase.lookupWords();
		String hasWord = """
				(SELECT sentence_id FROM sentence_word WHERE language = :language AND lower(lemma) = :word%1$d
				 UNION SELECT sentence_id FROM sentence_word
				 WHERE language = :language AND f_unaccent(lower(form)) = f_unaccent(:word%1$d))
				""";
		var statement = jdbc
			.sql(IntStream.range(0, words.size()).mapToObj(hasWord::formatted).collect(Collectors.joining(" INTERSECT ")))
			.param("language", phrase.language());
		for (int i = 0; i < words.size(); i++) {
			statement = statement.param("word" + i, words.get(i));
		}
		return statement.query(Long.class).list();
	}

}
