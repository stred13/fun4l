package com.fun4l.langrot_backend;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-8 */
class EditAndDeleteTest extends IntegrationTest {

	private int id;

	@BeforeEach
	void addCorrectedText() throws Exception {
		analyzer.returns(sentence("He sat.").word("sat", "sit", "VERB").rule("past-simple", "sat"));
		id = addText(Map.of("content", "He sat.", "note", "old note", "source", "old source"));
		getText(id).andExpect(jsonPath("$.hasCorrections").value(false));
		int sentenceId = read(getText(id), "$.sentences[0].id");
		send(post("/api/sentences/{id}/rules", sentenceId), Map.of("ruleId", "passive"))
			.andExpect(status().isCreated());
	}

	private ResultActions edit(Object changes) throws Exception {
		return send(patch("/api/texts/{id}", id), changes);
	}

	@Test
	void editsNoteAndSourceWithoutANewAnalysis() throws Exception {
		int callsBefore = analyzer.calls();
		edit(Map.of("note", "điều kiện", "content", "He sat.")).andExpect(status().isOk())
			.andExpect(jsonPath("$.note").value("điều kiện"))
			.andExpect(jsonPath("$.source").value("old source"))
			.andExpect(jsonPath("$.hasCorrections").value(true))
			.andExpect(jsonPath("$.sentences[0].rules", hasSize(2)));
		assertThat(analyzer.calls()).isEqualTo(callsBefore);
		assertThat(jdbc.queryForList("SELECT note FROM sentence", String.class)).containsExactly("điều kiện");

		edit(Map.of("note", "", "source", "new")).andExpect(jsonPath("$.note").value(nullValue()))
			.andExpect(jsonPath("$.source").value("new"));
	}

	@Test
	void newContentIsAnalyzedAgainAndLosesTheCorrections() throws Exception {
		analyzer.returns(sentence("He sat.").rule("past-simple", "sat"), sentence("I sit."));
		edit(Map.of("content", "He sat. I sit.")).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ANALYZED"))
			.andExpect(jsonPath("$.hasCorrections").value(false))
			.andExpect(jsonPath("$.note").value("old note"))
			.andExpect(jsonPath("$.sentences[*].text").value(contains("He sat.", "I sit.")))
			.andExpect(jsonPath("$.sentences[0].rules[*].ruleId").value(contains("past-simple")));
	}

	@Test
	void newContentIsKeptWhenTheAnalyzerIsUnavailable() throws Exception {
		analyzer.stop();
		edit(Map.of("content", "I sit.")).andExpect(status().isOk())
			.andExpect(jsonPath("$.content").value("I sit."))
			.andExpect(jsonPath("$.status").value("PENDING"))
			.andExpect(jsonPath("$.sentences", hasSize(0)));
	}

	@Test
	void rejectsBlankOrTooLongContent() throws Exception {
		edit(Map.of("content", " \n ")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("content must not be blank"));
		edit(Map.of("content", "a".repeat(10_001))).andExpect(status().isBadRequest());
		getText(id).andExpect(jsonPath("$.content").value("He sat."));
	}

	@Test
	void deletingATextRemovesItsSentencesWordsAndTags() throws Exception {
		analyzer.returns(sentence("Another one.").word("one", "one", "NOUN"));
		int other = addText(Map.of("content", "Another one."));

		mvc.perform(delete("/api/texts/{id}", id)).andExpect(status().isNoContent());

		getText(id).andExpect(status().isNotFound());
		getText(other).andExpect(status().isOk());
		for (String table : List.of("text", "sentence", "sentence_word")) {
			assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)).as(table).isEqualTo(1);
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM sentence_rule", Long.class)).isZero();
		mvc.perform(delete("/api/texts/{id}", id)).andExpect(status().isNotFound());
		edit(Map.of("note", "x")).andExpect(status().isNotFound());
	}

}
