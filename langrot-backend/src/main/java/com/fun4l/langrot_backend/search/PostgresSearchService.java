package com.fun4l.langrot_backend.search;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fun4l.langrot_backend.web.PageView;

/** Search as described in docs/SPEC.md, section 7. */
@Service
class PostgresSearchService implements SearchService {

	private static final int MIN_LENGTH = 2;

	private static final int PAGE_SIZE = 20;

	private static final int MAX_COMPARED = 1000;

	/** Jumps from one base form to the next in the index, because a common word has very many rows. */
	private static final String TERMS = """
			SELECT f_unaccent(term) AS term, ARRAY(
			  WITH RECURSIVE base AS (
			    (SELECT lemma FROM sentence_word
			     WHERE language = :language AND f_unaccent(lower(form)) = f_unaccent(term) ORDER BY lemma LIMIT 1)
			    UNION ALL
			    SELECT (SELECT w.lemma FROM sentence_word w
			            WHERE w.language = :language AND f_unaccent(lower(w.form)) = f_unaccent(term)
			              AND w.lemma > base.lemma
			            ORDER BY w.lemma LIMIT 1)
			    FROM base WHERE base.lemma IS NOT NULL
			  )
			  SELECT f_unaccent(lower(lemma)) FROM base WHERE lemma IS NOT NULL
			) AS base_forms
			FROM unnest(string_to_array(:terms, ' ')) WITH ORDINALITY AS input (term, position)
			ORDER BY position
			""";

	/**
	 * Finds all hits, then sorts them for one page. A newer text has a higher id, so the newest come first without a
	 * join. The placeholders are: what the score needs, the condition, and the score.
	 */
	private static final String SENTENCES = """
			WITH hit AS MATERIALIZED (
			  SELECT s.id, s.text_id, s.position, %s AS basis
			  FROM sentence s
			  WHERE %s
			    AND s.language = :language
			    AND (:ruleId::text IS NULL OR EXISTS (
			      SELECT FROM sentence_rule r WHERE r.sentence_id = s.id AND r.rule_id = :ruleId AND NOT r.removed))
			), page AS (
			  SELECT id, text_id, position, %s AS score FROM hit
			  ORDER BY score DESC, text_id DESC, position
			  LIMIT :limit OFFSET :offset
			)
			SELECT (SELECT count(*) FROM hit) AS total, s.id, s.text_id, s.body, s.note
			FROM (SELECT) AS always LEFT JOIN page ON true LEFT JOIN sentence s ON s.id = page.id
			ORDER BY page.score DESC, page.text_id DESC, page.position
			""";

	private final JdbcClient jdbc;

	PostgresSearchService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	private record Term(String text, List<String> baseForms) {

		/** The beginning of a word, or one of the base forms. */
		String toTsQuery() {
			return Stream.concat(Stream.of(quote(text) + ":*"), baseForms.stream().map(Term::quote))
				.collect(Collectors.joining(" | ", "(", ")"));
		}

		/** Inside quotes, PostgreSQL reads operators as plain text. */
		private static String quote(String word) {
			return "'" + word.replace("\\", "\\\\").replace("'", "''") + "'";
		}

	}

	@Override
	@Transactional(readOnly = true)
	public Results search(String query, String language, String ruleId, int page) {
		String words = plainWords(query);
		if (words.length() < MIN_LENGTH) {
			return new Results(new PageView<>(List.of(), page, 0, 0), false, List.of(), List.of());
		}
		// The words decide which plan is fast, so PostgreSQL must see them when it plans. Compiling a plan takes
		// longer than running it here.
		jdbc.sql("SELECT set_config('plan_cache_mode', 'force_custom_plan', true), set_config('jit', 'off', true)")
			.query()
			.singleRow();
		List<Term> terms = jdbc.sql(TERMS)
			.param("terms", words)
			.param("language", language)
			.query((row, i) -> new Term(row.getString("term"),
					List.of((String[]) row.getArray("base_forms").getArray())))
			.list();
		String tsQuery = terms.stream().map(Term::toTsQuery).collect(Collectors.joining(" & "));

		var sentences = matching(tsQuery, language, ruleId, page);
		boolean similarOnly = false;
		if (sentences.totalItems() == 0) {
			sentences = similar(terms, language, ruleId, page);
			similarOnly = sentences.totalItems() > 0;
		}
		return new Results(sentences, similarOnly, rules(tsQuery, language), vocabulary(tsQuery, language));
	}

	/** Lowercase words with one space between them. Words without a letter or digit are dropped. */
	private static String plainWords(String query) {
		return Stream.of(Normalizer.normalize(query, Normalizer.Form.NFC).toLowerCase(Locale.ROOT).split("[\\s\\x00]+"))
			.filter(word -> word.codePoints().anyMatch(Character::isLetterOrDigit))
			.map(word -> word.replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", ""))
			.collect(Collectors.joining(" "));
	}

	private PageView<SentenceHit> matching(String tsQuery, String language, String ruleId, int page) {
		return sentences("ts_rank(s.tsv, to_tsquery('simple', :query))", "s.tsv @@ to_tsquery('simple', :query)",
				"basis", Map.of("query", tsQuery), language, ruleId, page);
	}

	/**
	 * Every word must match as usual or look like a word in the sentence. The most similar come first, unless there are
	 * so many that comparing them all again is slow.
	 */
	private PageView<SentenceHit> similar(List<Term> terms, String language, String ruleId, int page) {
		var scores = new ArrayList<String>();
		var conditions = new ArrayList<String>();
		var params = new HashMap<String, Object>();
		for (int i = 0; i < terms.size(); i++) {
			scores.add("word_similarity(:word" + i + ", basis)");
			String looksAlike = ":word" + i + " <% f_unaccent(lower(s.body))";
			params.put("word" + i, terms.get(i).text());
			if (exists(terms.get(i), language)) {
				conditions.add("(s.tsv @@ to_tsquery('simple', :query" + i + ") OR " + looksAlike + ")");
				params.put("query" + i, terms.get(i).toTsQuery());
			}
			else {
				conditions.add(looksAlike);
			}
		}
		String score = "CASE WHEN (SELECT count(*) FROM hit) <= " + MAX_COMPARED + " THEN " + String.join(" + ", scores)
				+ " ELSE 0 END";
		return sentences("f_unaccent(lower(s.body))", String.join(" AND ", conditions), score, params, language, ruleId, page);
	}

	private boolean exists(Term term, String language) {
		return jdbc
			.sql("SELECT EXISTS (SELECT FROM sentence WHERE tsv @@ to_tsquery('simple', :query) AND language = :language)")
			.param("language", language)
			.param("query", term.toTsQuery())
			.query(Boolean.class)
			.single();
	}

	private PageView<SentenceHit> sentences(String basis, String condition, String score, Map<String, ?> params,
			String language, String ruleId, int page) {
		long[] total = { 0 };
		var items = new ArrayList<SentenceHit>();
		jdbc.sql(SENTENCES.formatted(basis, condition, score))
			.params(params)
			.param("language", language)
			.param("ruleId", ruleId)
			.param("limit", PAGE_SIZE)
			.param("offset", (long) page * PAGE_SIZE)
			.query(row -> {
				total[0] = row.getLong("total");
				if (row.getString("body") != null) {
					items.add(new SentenceHit(row.getLong("id"), row.getLong("text_id"), row.getString("body"),
							row.getString("note")));
				}
			});
		return new PageView<>(items, page, Math.toIntExact((total[0] + PAGE_SIZE - 1) / PAGE_SIZE), total[0]);
	}

	private List<RuleHit> rules(String tsQuery, String language) {
		return jdbc.sql("""
				SELECT id, name, structure
				FROM grammar_rule, to_tsquery('simple', :query) AS query,
				  LATERAL (SELECT setweight(to_tsvector('simple', f_unaccent(lower(name))), 'A') ||
				    setweight(to_tsvector('simple', f_unaccent(lower(explanation_en || ' ' || explanation_vi))), 'D') AS tsv)
				WHERE tsv @@ query AND language = :language
				ORDER BY ts_rank(tsv, query) DESC, name
				""").param("query", tsQuery).param("language", language).query(RuleHit.class).list();
	}

	private List<VocabularyHit> vocabulary(String tsQuery, String language) {
		return jdbc.sql("""
				SELECT id, lemma, pos, meaning_en, meaning_vi, status
				FROM vocabulary, to_tsquery('simple', :query) AS query,
				  LATERAL (SELECT setweight(to_tsvector('simple', f_unaccent(lower(lemma))), 'A') ||
				    setweight(to_tsvector('simple', f_unaccent(lower(concat_ws(' ', meaning_en, meaning_vi)))), 'D') AS tsv)
				WHERE tsv @@ query AND language = :language
				ORDER BY ts_rank(tsv, query) DESC, lemma, pos
				LIMIT :limit
				""")
			.param("query", tsQuery)
			.param("language", language)
			.param("limit", PAGE_SIZE)
			.query(VocabularyHit.class)
			.list();
	}

}
