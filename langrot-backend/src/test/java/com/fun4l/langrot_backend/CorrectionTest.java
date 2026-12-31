package com.fun4l.langrot_backend;

import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-3 */
class CorrectionTest extends IntegrationTest {

	private static final String TEXT = "He gave up smoking.";

	private int textId;

	private int sentenceId;

	@BeforeEach
	void addAnalyzedText() throws Exception {
		analyzer.returns(sentence(TEXT).word("gave", "give", "VERB")
			.rule("past-simple", "gave")
			.rule("comparative", "smoking"));
		textId = addText(Map.of("content", TEXT));
		sentenceId = read(getText(textId), "$.sentences[0].id");
	}

	private ResultActions add(Object body) throws Exception {
		return send(post("/api/sentences/{id}/rules", sentenceId), body);
	}

	private ResultActions remove(String ruleId) throws Exception {
		return mvc.perform(delete("/api/sentences/{id}/rules/{rule}", sentenceId, ruleId));
	}

	private ResultActions analyzeAgain() throws Exception {
		return mvc.perform(post("/api/texts/{id}/analyze", textId)).andExpect(status().isOk());
	}

	private static ResultMatcher rules(String... idsWithOrigin) {
		return result -> {
			List<Map<String, Object>> tags = JsonPath
				.read(result.getResponse().getContentAsString(), "$.sentences[*].rules[*]");
			assertThat(tags.stream().map(tag -> tag.get("ruleId") + " " + tag.get("origin")))
				.containsExactlyInAnyOrder(idsWithOrigin);
		};
	}

	@Test
	void removesAWrongRuleAndAddsAMissingOne() throws Exception {
		remove("comparative").andExpect(status().isNoContent());
		add(Map.of("ruleId", "phrasal-verb", "matches",
				List.of(List.of(Map.of("start", 3, "end", 7), Map.of("start", 8, "end", 10)))))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.origin").value("MANUAL"))
			.andExpect(jsonPath("$.matches[0][*].start").value(contains(3, 8)));

		getText(textId).andExpect(rules("past-simple AUTO", "phrasal-verb MANUAL"));
	}

	@Test
	void theCatalogListsTheRulesToAdd() throws Exception {
		mvc.perform(get("/api/rules"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(21)))
			.andExpect(jsonPath("$[?(@.id == 'passive')].name").value(contains("Passive")));
	}

	@Test
	void correctionsSurviveANewAnalysis() throws Exception {
		remove("comparative");
		add(Map.of("ruleId", "phrasal-verb"));

		// The analyzer has changed: past-simple is gone and gerund is new.
		analyzer.returns(sentence(TEXT).word("gave", "give", "VERB")
			.rule("comparative", "smoking")
			.rule("gerund", "smoking"));
		analyzeAgain().andExpect(rules("gerund AUTO", "phrasal-verb MANUAL"));
		analyzeAgain().andExpect(rules("gerund AUTO", "phrasal-verb MANUAL"))
			.andExpect(jsonPath("$.sentences[0].id").value(sentenceId))
			.andExpect(jsonPath("$.sentences[0].words", hasSize(1)));
	}

	@Test
	void aManualRuleStaysManualWhenTheAppFindsItToo() throws Exception {
		add(Map.of("ruleId", "gerund"));
		analyzer.returns(sentence(TEXT).rule("gerund", "smoking"));
		analyzeAgain().andExpect(rules("gerund MANUAL"));
	}

	@Test
	void aRemovedManualRuleDoesNotComeBack() throws Exception {
		add(Map.of("ruleId", "gerund"));
		remove("gerund").andExpect(status().isNoContent());
		analyzer.returns(sentence(TEXT).rule("gerund", "smoking"));
		analyzeAgain().andExpect(rules());
	}

	@Test
	void aRemovedRuleCanBeAddedBack() throws Exception {
		remove("past-simple");
		add(Map.of("ruleId", "past-simple")).andExpect(status().isCreated())
			.andExpect(jsonPath("$.matches[0][0].start").value(3));
		analyzer.returns(sentence(TEXT));
		analyzeAgain().andExpect(rules("past-simple MANUAL"));
	}

	@Test
	void aNewAnalysisUpdatesTheWordsOfAnAutomaticRule() throws Exception {
		analyzer.returns(sentence(TEXT).rule("past-simple", "gave", "up"));
		analyzeAgain().andExpect(jsonPath("$.sentences[0].rules[0].matches[0]", hasSize(2)));
	}

	@Test
	void correctionsStayOnTheirSentenceWhenOthersChange() throws Exception {
		remove("comparative");
		analyzer.returns(sentence("New first part."), sentence(TEXT).rule("comparative", "smoking"),
				sentence(TEXT).rule("comparative", "smoking"));
		analyzeAgain().andExpect(jsonPath("$.sentences[*].text").value(contains("New first part.", TEXT, TEXT)))
			.andExpect(jsonPath("$.sentences[1].id").value(sentenceId))
			.andExpect(jsonPath("$.sentences[1].rules", hasSize(0)))
			.andExpect(jsonPath("$.sentences[2].rules", hasSize(1)));
	}

	@Test
	void refusesImpossibleCorrections() throws Exception {
		add(Map.of("ruleId", "past-simple")).andExpect(status().isConflict());
		add(Map.of("ruleId", "no-such-rule")).andExpect(status().isNotFound());
		add(Map.of()).andExpect(status().isBadRequest());
		add(Map.of("ruleId", "gerund", "matches", List.of(List.of(Map.of("start", 11, "end", 99)))))
			.andExpect(status().isBadRequest());
		remove("gerund").andExpect(status().isNotFound());
		remove("comparative").andExpect(status().isNoContent());
		remove("comparative").andExpect(status().isNotFound());
		mvc.perform(delete("/api/sentences/999999/rules/gerund")).andExpect(status().isNotFound());
	}

}
