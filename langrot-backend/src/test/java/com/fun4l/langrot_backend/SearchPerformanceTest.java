package com.fun4l.langrot_backend;

import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-7: under 100 ms with 100,000 sentences. Run it with: ./gradlew performanceTest */
@Tag("performance")
class SearchPerformanceTest extends IntegrationTest {

	private static final int RUNS = 20;

	/** Like in real language, a few words are very common and most are rare. */
	private static final String DATA = """
			SELECT setseed(0.5);
			CREATE TEMP TABLE common AS SELECT row_number() OVER () AS n, split_part(w, '/', 1) AS form, split_part(w, '/', 2) AS lemma
			FROM unnest(string_to_array('the/the to/to and/and a/a of/of I/I in/in is/be it/it you/you that/that he/he was/be for/for on/on are/be with/with they/they be/be at/at have/have this/this from/from had/have went/go go/go gone/go market/market we/we she/she time/time made/make make/make home/home think/think thought/think people/people year/year good/good better/good', ' ')) AS w;
			CREATE TEMP TABLE word AS
			SELECT n, coalesce(c.form, r.w) AS form, coalesce(c.lemma, r.w) AS lemma
			FROM (SELECT n, (SELECT string_agg(substr('bcdfghklmnprstvw', 1 + (random() * 15)::int, 1) || substr('aeiou', 1 + (random() * 4)::int, 1), '')
			      FROM generate_series(1, 2 + n % 3)) AS w FROM generate_series(1, 20000) n) r LEFT JOIN common c USING (n);
			CREATE UNIQUE INDEX ON word (n);
			INSERT INTO text SELECT g, 'en', 'x', CASE WHEN g % 10 = 0 THEN 'câu điều kiện' END, NULL, 'ANALYZED', now() - g * interval '1 minute', (SELECT id FROM collection WHERE is_default AND language = 'en') FROM generate_series(1000001, 1020000) g;
			CREATE TEMP TABLE pick AS
			SELECT s, p, w.form, w.lemma FROM (SELECT s, p, floor(power(20000, random()))::int AS n
			  FROM generate_series(1000001, 1100000) s, generate_series(1, 12) p) x JOIN word w USING (n);
			INSERT INTO sentence (id, language, text_id, position, body, lemmas, note)
			SELECT s, 'en', 1000001 + (s - 1000001) / 5, s % 5, string_agg(form, ' ' ORDER BY p) || '.', string_agg(lemma, ' ' ORDER BY p),
			  CASE WHEN (1000001 + (s - 1000001) / 5) % 10 = 0 THEN 'câu điều kiện' END FROM pick GROUP BY s;
			INSERT INTO sentence_word SELECT 1000000 + row_number() OVER (), s, p, p + 1, form, lemma, 'X', '', 'en' FROM pick;
			INSERT INTO sentence_rule SELECT 1000000 + row_number() OVER (), s, r.id, '[]', 'AUTO', false
			FROM generate_series(1000001, 1100000) s, grammar_rule r WHERE r.language = 'en' AND random() < 0.15;
			""";

	@Test
	void answersInUnder100Milliseconds() throws Exception {
		jdbc.execute(DATA);
		jdbc.execute("VACUUM ANALYZE");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM sentence", Long.class)).isEqualTo(100_000);

		var tooSlow = new ArrayList<String>();
		for (String query : new String[] { "go", "went", "mark", "market home", "dieu kien", "markt", "th", "the", "to the",
				"ba", "xylophone", "markt thoght", "the&ruleId=passive", "went&ruleId=passive", "the&page=50" }) {
			var times = new ArrayList<Double>();
			long hits = 0;
			for (int run = -5; run < RUNS; run++) {
				long start = System.nanoTime();
				var response = mvc.perform(get("/api/search?q=" + query));
				double millis = (System.nanoTime() - start) / 1e6;
				response.andExpect(status().isOk());
				hits = ((Number) read(response, "$.sentences.totalItems")).longValue();
				if (run >= 0) {
					times.add(millis);
				}
			}
			Collections.sort(times);
			String result = "%-22s %6d hits  median %5.1f ms  slowest %5.1f ms".formatted(query, hits,
					times.get(RUNS / 2), times.get(RUNS - 1));
			System.out.println("SEARCH " + result);
			if (times.get(RUNS / 2) >= 100) {
				tooSlow.add(result);
			}
		}
		assertThat(tooSlow).isEmpty();
	}

}
