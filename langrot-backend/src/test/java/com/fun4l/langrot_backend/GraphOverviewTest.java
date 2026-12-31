package com.fun4l.langrot_backend;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-11 */
class GraphOverviewTest extends IntegrationTest {

	private int add(String body, String... rules) throws Exception {
		var sentence = sentence(body);
		for (String rule : rules) {
			sentence.rule(rule, body.split(" ")[0]);
		}
		analyzer.returns(sentence);
		return read(getText(addText(Map.of("content", body))), "$.sentences[0].id");
	}

	private ResultActions graph(String query) throws Exception {
		return mvc.perform(get("/api/graph/sentences" + query));
	}

	@Test
	void showsAllSentencesNewestFirst() throws Exception {
		int first = add("It was built.", "passive");
		int second = add("It rains.");
		graph("").andExpect(status().isOk())
			.andExpect(jsonPath("$.nodes[*].id").value(contains("sentence-" + second, "sentence-" + first)))
			.andExpect(jsonPath("$.links", hasSize(0)))
			.andExpect(jsonPath("$.hidden").value(0));
	}

	@Test
	void showsTheChosenNumberOfSentences() throws Exception {
		for (int i = 0; i < 60; i++) {
			add("Sold " + i + ".", "passive");
		}
		graph("").andExpect(jsonPath("$.nodes", hasSize(50))).andExpect(jsonPath("$.hidden").value(10));
		graph("?limit=10").andExpect(jsonPath("$.nodes", hasSize(10)))
			.andExpect(jsonPath("$.nodes[0].label").value("Sold 59."))
			.andExpect(jsonPath("$.hidden").value(50));
		// The rules do not take the place of a sentence.
		graph("?limit=10&rule=passive").andExpect(jsonPath("$.nodes", hasSize(11)))
			.andExpect(jsonPath("$.links", hasSize(10)))
			.andExpect(jsonPath("$.hidden").value(50));
		graph("?limit=500").andExpect(jsonPath("$.nodes", hasSize(60)));
		graph("?limit=0").andExpect(status().isBadRequest());
		graph("?limit=501").andExpect(status().isBadRequest());
	}

	@Test
	void linksTheSelectedRulesToEverySentenceThatUsesThem() throws Exception {
		int both = add("Being told helps.", "passive", "gerund", "past-simple");
		int one = add("It was built.", "passive");
		add("He sat.", "past-simple");
		graph("?rule=passive&rule=gerund")
			.andExpect(jsonPath("$.nodes[*].id")
				.value(contains("rule-passive", "rule-gerund", "sentence-" + one, "sentence-" + both)))
			.andExpect(jsonPath("$.links[?(@.sentence == 'sentence-" + both + "')].target")
				.value(contains("rule-gerund", "rule-passive")))
			.andExpect(jsonPath("$.links[?(@.sentence == 'sentence-" + one + "')].target").value(contains("rule-passive")))
			.andExpect(jsonPath("$.hidden").value(0));
	}

	@Test
	void leavesOutRemovedRulesAndKeepsARuleWithoutSentences() throws Exception {
		int id = add("Being told helps.", "gerund");
		mvc.perform(delete("/api/sentences/{id}/rules/gerund", id)).andExpect(status().isNoContent());
		graph("?rule=gerund").andExpect(jsonPath("$.nodes[*].id").value(contains("rule-gerund")));
		graph("?rule=unknown").andExpect(status().isOk()).andExpect(jsonPath("$.nodes", hasSize(0)));
	}

}
