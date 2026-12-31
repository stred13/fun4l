package com.fun4l.langrot_backend;

import java.text.Normalizer;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-7 */
class SearchTest extends IntegrationTest {

	private static final String GO = "They go by train.";

	private static final String WENT = "We went home.";

	private static final String GONE = "She has gone out.";

	private static final String MARKET = "The market opens at 8:30.";

	private int marketId;

	@BeforeEach
	void addTexts() throws Exception {
		jdbc.update("DELETE FROM vocabulary");
		add(sentence(GO).word("go", "go", "VERB").rule("present-simple", "go"), null);
		add(sentence(WENT).word("went", "go", "VERB").rule("past-simple", "went"), null);
		add(sentence(GONE).word("gone", "go", "VERB").rule("present-perfect", "has", "gone"), "câu điều kiện");
		marketId = add(sentence(MARKET).word("market", "market", "NOUN").rule("present-simple", "opens"), null);
	}

	private int add(FakeAnalyzer.Sentence sentence, String note) throws Exception {
		analyzer.returns(sentence);
		return addText(note == null ? Map.of("content", "x") : Map.of("content", "x", "note", note));
	}

	private ResultActions search(String query) throws Exception {
		return mvc.perform(get("/api/search").param("q", query)).andExpect(status().isOk());
	}

	private List<String> found(String query) throws Exception {
		return read(search(query), "$.sentences.items[*].text");
	}

	@Test
	void findsEveryFormOfAWord() throws Exception {
		assertThat(found("go")).containsExactlyInAnyOrder(GO, WENT, GONE);
		assertThat(found("went")).containsExactlyInAnyOrder(GO, WENT, GONE);
		assertThat(found("WENT")).startsWith(WENT);
	}

	@Test
	void findsTheBeginningOfAWord() throws Exception {
		assertThat(found("mark")).containsExactly(MARKET);
		assertThat(found("arket opens")).as("not the middle").doesNotContain(WENT);
		search("mark").andExpect(jsonPath("$.similarOnly").value(false));
	}

	@ParameterizedTest
	@ValueSource(strings = { "dieu kien", "điều kiện", "DIEU", "gone dieu" })
	void findsNotesWithoutAccents(String query) throws Exception {
		assertThat(found(query)).containsExactly(GONE);
	}

	@Test
	void findsAccentsThatWereTypedSeparately() throws Exception {
		assertThat(found(Normalizer.normalize("điều kiện", Normalizer.Form.NFD))).containsExactly(GONE);
		send(patch("/api/texts/{id}", marketId), Map.of("note", Normalizer.normalize("buổi sáng", Normalizer.Form.NFD)));
		assertThat(found("buoi sang")).containsExactly(MARKET);
	}

	@Test
	void findsASimilarWordOnlyWhenNothingMatches() throws Exception {
		search("markt").andExpect(jsonPath("$.similarOnly").value(true))
			.andExpect(jsonPath("$.sentences.items[*].text").value(contains(MARKET)));
		assertThat(found("markt opens")).containsExactly(MARKET);
		assertThat(found("xylophone")).isEmpty();
	}

	@Test
	void allWordsMustMatch() throws Exception {
		assertThat(found("went home")).containsExactly(WENT);
		assertThat(found("home train")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "market & !opens", "market | (", "'market':*", "market \\ ' \"", "market <-> opens", "8:30", "market," })
	void readsEverythingAsPlainWords(String query) throws Exception {
		assertThat(found(query)).containsExactly(MARKET);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "m", " & ", "!!!" })
	void needsTwoCharacters(String query) throws Exception {
		assertThat(found(query)).isEmpty();
	}

	@Test
	void filtersByRuleButNotByRemovedRules() throws Exception {
		mvc.perform(get("/api/search?q=go&ruleId=past-simple"))
			.andExpect(jsonPath("$.sentences.items[*].text").value(contains(WENT)))
			.andExpect(jsonPath("$.sentences.totalItems").value(1));
		int id = read(search("home"), "$.sentences.items[0].id");
		mvc.perform(delete("/api/sentences/{id}/rules/past-simple", id)).andExpect(status().isNoContent());
		mvc.perform(get("/api/search?q=go&ruleId=past-simple")).andExpect(jsonPath("$.sentences.items", hasSize(0)));
	}

	@Test
	void groupsRulesAndVocabulary() throws Exception {
		jdbc.update("""
				INSERT INTO vocabulary (id, language, lemma, pos, meaning_en, meaning_vi, status) VALUES
				(1, 'en', 'go', 'VERB', 'move somewhere', 'đi', 'LEARNING'), (2, 'en', 'market', 'NOUN', NULL, 'chợ', 'KNOWN')""");
		search("went").andExpect(jsonPath("$.vocabulary[*].lemma").value(contains("go")));
		search("cho").andExpect(jsonPath("$.vocabulary[*].lemma").value(contains("market")));
		search("passive").andExpect(jsonPath("$.rules[0].id").value("passive"));
		search("dieu kien").andExpect(jsonPath("$.rules[*].id").value(hasItem("conditional-0")));
	}

	@Test
	void returnsPagesOf20WithTheNewestFirst() throws Exception {
		for (int i = 1; i <= 21; i++) {
			add(sentence("Lamp " + i + "."), null);
		}
		search("lamp").andExpect(jsonPath("$.sentences.items", hasSize(20)))
			.andExpect(jsonPath("$.sentences.items[0].text").value("Lamp 21."))
			.andExpect(jsonPath("$.sentences.totalItems").value(21))
			.andExpect(jsonPath("$.sentences.totalPages").value(2));
		mvc.perform(get("/api/search?q=lamp&page=1"))
			.andExpect(jsonPath("$.sentences.items[*].text").value(contains("Lamp 1.")));
		mvc.perform(get("/api/search?q=lamp&page=2"))
			.andExpect(jsonPath("$.sentences.items", hasSize(0)))
			.andExpect(jsonPath("$.sentences.totalItems").value(21))
			.andExpect(jsonPath("$.similarOnly").value(false));
	}

}
