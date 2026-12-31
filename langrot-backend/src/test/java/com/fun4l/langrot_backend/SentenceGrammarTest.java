package com.fun4l.langrot_backend;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** US-2 */
class SentenceGrammarTest extends IntegrationTest {

	@Test
	void showsEveryRuleWithItsMatchingWords() throws Exception {
		String text = "If I had known, I would have come earlier.";
		analyzer.returns(sentence(text).rule("past-perfect", "had", "known")
			.rule("modal-verb", "would", "have", "come")
			.rule("conditional-3", "If", "had", "known", "would", "have", "come")
			.rule("comparative", "earlier"));

		getText(addText(Map.of("content", text)))
			.andExpect(jsonPath("$.sentences[0].rules[*].ruleId")
				.value(contains("past-perfect", "modal-verb", "conditional-3", "comparative")))
			.andExpect(jsonPath("$.sentences[0].rules[*].origin").value(contains("AUTO", "AUTO", "AUTO", "AUTO")))
			.andExpect(jsonPath("$.sentences[0].rules[0].name").value("Past perfect"))
			// The words of conditional-3 are not all next to each other.
			.andExpect(jsonPath("$.sentences[0].rules[2].matches", hasSize(1)))
			.andExpect(jsonPath("$.sentences[0].rules[2].matches[0][*].start").value(contains(0, 5, 9, 18, 24, 29)))
			.andExpect(jsonPath("$.sentences[0].rules[2].matches[0][*].end").value(contains(2, 8, 14, 23, 28, 33)));
	}

	@Test
	void keepsBothPlacesWhenARuleMatchesTwice() throws Exception {
		String text = "He sat and she stood.";
		analyzer.returns(sentence(text).rule("past-simple", "sat").rule("past-simple", "stood"));

		getText(addText(Map.of("content", text))).andExpect(jsonPath("$.sentences[0].rules", hasSize(1)))
			.andExpect(jsonPath("$.sentences[0].rules[0].matches[*][0].start").value(contains(3, 15)));
	}

	@Test
	void aSentenceWithoutRulesHasAnEmptyList() throws Exception {
		analyzer.returns(sentence("Good morning!"));
		getText(addText(Map.of("content", "Good morning!")))
			.andExpect(jsonPath("$.sentences[0].rules", hasSize(0)));
	}

	@Test
	void ignoresARuleThatIsNotInTheCatalog() throws Exception {
		analyzer.returns(sentence("He sat.").rule("brand-new-rule", "sat").rule("past-simple", "sat"));
		getText(addText(Map.of("content", "He sat.")))
			.andExpect(jsonPath("$.sentences[0].rules[*].ruleId").value(contains("past-simple")));
	}

}
