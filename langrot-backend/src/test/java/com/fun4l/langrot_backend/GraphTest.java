package com.fun4l.langrot_backend;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-5 */
class GraphTest extends IntegrationTest {

	private int add(String body, String... rules) throws Exception {
		var sentence = sentence(body);
		for (String rule : rules) {
			sentence.rule(rule, body.split(" ")[0]);
		}
		analyzer.returns(sentence);
		return read(getText(addText(Map.of("content", body))), "$.sentences[0].id");
	}

	private ResultActions graph(String query) throws Exception {
		return mvc.perform(get("/api/graph?" + query));
	}

	@Test
	void linksASentenceToAllOfItsRules() throws Exception {
		int id = add("It was built.", "passive", "past-simple");
		graph("sentenceId=" + id).andExpect(status().isOk())
			.andExpect(jsonPath("$.nodes[*].id").value(contains("sentence-" + id, "rule-passive", "rule-past-simple")))
			.andExpect(jsonPath("$.nodes[*].type").value(contains("SENTENCE", "RULE", "RULE")))
			.andExpect(jsonPath("$.nodes[0].label").value("It was built."))
			.andExpect(jsonPath("$.links[*].sentence").value(contains("sentence-" + id, "sentence-" + id)))
			.andExpect(jsonPath("$.links[*].target").value(containsInAnyOrder("rule-passive", "rule-past-simple")))
			.andExpect(jsonPath("$.hidden").value(0));
	}

	@Test
	void hidesBasicRules() throws Exception {
		int id = add("It was built.", "passive", "past-simple");
		graph("hideBasic=true&sentenceId=" + id)
			.andExpect(jsonPath("$.nodes[*].id").value(contains("sentence-" + id, "rule-passive")))
			.andExpect(jsonPath("$.hidden").value(0));
	}

	@Test
	void leavesOutRemovedRules() throws Exception {
		int id = add("It was built.", "passive", "gerund");
		mvc.perform(delete("/api/sentences/{id}/rules/gerund", id)).andExpect(status().isNoContent());
		graph("sentenceId=" + id).andExpect(jsonPath("$.links", hasSize(1)));
		graph("ruleId=gerund").andExpect(jsonPath("$.nodes", hasSize(1)));
	}

	@Test
	void showsTheNewestSentencesOfARuleAndCountsTheHiddenOnes() throws Exception {
		int oldest = add("Sold 0.", "passive");
		int newest = oldest;
		for (int i = 1; i < 52; i++) {
			newest = add("Sold " + i + ".", "passive");
		}
		graph("ruleId=passive").andExpect(jsonPath("$.nodes", hasSize(50)))
			.andExpect(jsonPath("$.links", hasSize(49)))
			.andExpect(jsonPath("$.nodes[0].id").value("rule-passive"))
			.andExpect(jsonPath("$.nodes[1].id").value("sentence-" + newest))
			.andExpect(jsonPath("$.hidden").value(3));

		// Opening a sentence does not push out the ones that were shown before.
		int withGerund = add("Selling is fun.", "gerund", "passive");
		graph("ruleId=passive&open=sentence-" + withGerund).andExpect(jsonPath("$.nodes", hasSize(50)))
			.andExpect(jsonPath("$.nodes[1].id").value("sentence-" + withGerund))
			.andExpect(jsonPath("$.nodes[2].id").value("sentence-" + newest))
			.andExpect(jsonPath("$.hidden").value(5));
	}

	@Test
	void openingNodesAddsTheirNeighborsAndEveryLinkBetweenThem() throws Exception {
		int first = add("It was built.", "passive", "past-simple");
		int second = add("It was sold.", "passive", "past-simple");
		int other = add("He sat.", "past-simple");
		String[] both = { "sentence-" + first, "sentence-" + second };

		graph("sentenceId=" + first + "&open=rule-passive")
			.andExpect(jsonPath("$.nodes[*].id")
				.value(containsInAnyOrder(both[0], both[1], "rule-passive", "rule-past-simple")))
			// The second sentence also uses the past simple, which was not opened.
			.andExpect(jsonPath("$.links", hasSize(4)));
		graph("sentenceId=" + first + "&open=rule-passive&open=rule-past-simple")
			.andExpect(jsonPath("$.nodes[*].id")
				.value(containsInAnyOrder(both[0], both[1], "sentence-" + other, "rule-passive", "rule-past-simple")));
		graph("hideBasic=true&sentenceId=" + first + "&open=rule-passive&open=rule-past-simple")
			.andExpect(jsonPath("$.nodes[*].id").value(containsInAnyOrder(both[0], both[1], "rule-passive")));
	}

	@Test
	void needsOneStartThatExists() throws Exception {
		graph("").andExpect(status().isBadRequest());
		graph("sentenceId=1&ruleId=passive").andExpect(status().isBadRequest());
		graph("sentenceId=999999").andExpect(status().isNotFound());
		graph("ruleId=nothing").andExpect(status().isNotFound());
		graph("ruleId=passive&open=nonsense").andExpect(status().isBadRequest());
		graph("ruleId=passive&open=sentence-999999").andExpect(status().isOk());
	}

}
