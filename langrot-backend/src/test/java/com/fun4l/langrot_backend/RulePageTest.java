package com.fun4l.langrot_backend;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-4 */
class RulePageTest extends IntegrationTest {

	private Map<String, Object> original;

	@BeforeEach
	void rememberExplanations() {
		original = jdbc.queryForMap("SELECT explanation_en, explanation_vi FROM grammar_rule WHERE id = 'passive'");
	}

	@AfterEach
	void restoreExplanations() {
		jdbc.update("UPDATE grammar_rule SET explanation_en = ?, explanation_vi = ? WHERE id = 'passive'",
				original.get("explanation_en"), original.get("explanation_vi"));
	}

	private int addPassive(String body, String word, String note) throws Exception {
		analyzer.returns(sentence("Hello."), sentence(body).rule("passive", "was", word));
		return addText(Map.of("content", body, "note", note));
	}

	private ResultActions examples(int page) throws Exception {
		return mvc.perform(get("/api/rules/passive/sentences").param("page", "" + page)).andExpect(status().isOk());
	}

	@Test
	void showsTheRule() throws Exception {
		mvc.perform(get("/api/rules/passive"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Passive"))
			.andExpect(jsonPath("$.structure").value(containsString("past participle")))
			.andExpect(jsonPath("$.level").value("B1"))
			.andExpect(jsonPath("$.explanationEn").value(original.get("explanation_en")))
			.andExpect(jsonPath("$.explanationVi").value(original.get("explanation_vi")));
		mvc.perform(get("/api/rules/nothing")).andExpect(status().isNotFound());
		mvc.perform(get("/api/rules/nothing/sentences")).andExpect(status().isNotFound());
	}

	@Test
	void listsExamplesNewestFirstWithTheirWordsAndNote() throws Exception {
		addPassive("It was built.", "built", "old");
		int newer = addPassive("It was sold.", "sold", "new");
		examples(0).andExpect(jsonPath("$.items[*].text").value(contains("It was sold.", "It was built.")))
			.andExpect(jsonPath("$.items[0].textId").value(newer))
			.andExpect(jsonPath("$.items[0].note").value("new"))
			.andExpect(jsonPath("$.items[0].matches[0][*].start").value(contains(3, 7)));
	}

	@Test
	void shows20ExamplesPerPage() throws Exception {
		for (int i = 0; i < 21; i++) {
			addPassive("It was sold " + i + ".", "sold", "n");
		}
		examples(0).andExpect(jsonPath("$.items", hasSize(20))).andExpect(jsonPath("$.totalPages").value(2));
		examples(1).andExpect(jsonPath("$.items[*].text").value(contains("It was sold 0.")));
	}

	@Test
	void removedRulesAreNotExamples() throws Exception {
		addPassive("It was built.", "built", "a");
		addPassive("It was sold.", "sold", "b");
		mvc.perform(get("/api/rules"))
			.andExpect(jsonPath("$[?(@.id == 'passive')].exampleCount").value(contains(2)))
			.andExpect(jsonPath("$[?(@.id == 'gerund')].exampleCount").value(contains(0)));

		int sentenceId = read(examples(0), "$.items[0].sentenceId");
		mvc.perform(delete("/api/sentences/{id}/rules/passive", sentenceId)).andExpect(status().isNoContent());
		examples(0).andExpect(jsonPath("$.items[*].text").value(contains("It was built.")));
		mvc.perform(get("/api/rules")).andExpect(jsonPath("$[?(@.id == 'passive')].exampleCount").value(contains(1)));
	}

	@Test
	void editsBothExplanations() throws Exception {
		send(patch("/api/rules/passive"), Map.of("explanationVi", "Của tôi")).andExpect(status().isOk())
			.andExpect(jsonPath("$.explanationEn").value(original.get("explanation_en")));
		send(patch("/api/rules/passive"), Map.of("explanationEn", "Mine")).andExpect(status().isOk());
		mvc.perform(get("/api/rules/passive"))
			.andExpect(jsonPath("$.explanationEn").value("Mine"))
			.andExpect(jsonPath("$.explanationVi").value("Của tôi"));
		for (String field : List.of("explanationEn", "explanationVi")) {
			send(patch("/api/rules/passive"), Map.of(field, " ")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value(field + " must not be blank"));
		}
	}

}
