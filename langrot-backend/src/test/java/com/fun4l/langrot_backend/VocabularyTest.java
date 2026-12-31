package com.fun4l.langrot_backend;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-6 */
class VocabularyTest extends IntegrationTest {

	@BeforeEach
	void forgetWords() {
		jdbc.update("DELETE FROM vocabulary");
	}

	private ResultActions save(String lemma, String pos, String meaningVi) throws Exception {
		return send(post("/api/vocabulary"), Map.of("lemma", lemma, "pos", pos, "meaningVi", meaningVi));
	}

	private ResultActions edit(int id, Object changes) throws Exception {
		return send(patch("/api/vocabulary/{id}", id), changes);
	}

	@Test
	void savesAWordWithOneOrBothMeanings() throws Exception {
		save("go", "VERB", " đi ").andExpect(status().isCreated())
			.andExpect(jsonPath("$.meaningVi").value("đi"))
			.andExpect(jsonPath("$.meaningEn").value(nullValue()))
			.andExpect(jsonPath("$.status").value("LEARNING"));
		send(post("/api/vocabulary"),
				Map.of("lemma", "market", "pos", "NOUN", "meaningEn", "a place to buy", "meaningVi", "chợ"))
			.andExpect(status().isCreated());
		save("home", "NOUN", " ").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("Enter an English or a Vietnamese meaning."));
		save("go", "VERB", "đi").andExpect(status().isConflict());
		save("go", "NOUN", "lượt").andExpect(status().isCreated());
	}

	@Test
	void changesTheStatusAndMeanings() throws Exception {
		int id = read(save("go", "VERB", "đi"), "$.id");
		edit(id, Map.of("status", "KNOWN")).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("KNOWN"))
			.andExpect(jsonPath("$.meaningVi").value("đi"));
		edit(id, Map.of("meaningVi", "")).andExpect(status().isBadRequest());
		edit(id, Map.of("meaningVi", "", "meaningEn", "move")).andExpect(status().isOk());
		mvc.perform(get("/api/vocabulary/{id}", id))
			.andExpect(jsonPath("$.meaningEn").value("move"))
			.andExpect(jsonPath("$.meaningVi").value(nullValue()))
			.andExpect(jsonPath("$.status").value("KNOWN"));
		edit(id, Map.of("status", "FORGOTTEN")).andExpect(status().isBadRequest());
	}

	@Test
	void listsWordsByStatusAndFindsOne() throws Exception {
		int id = read(save("market", "NOUN", "chợ"), "$.id");
		save("go", "VERB", "đi");
		edit(id, Map.of("status", "KNOWN"));
		mvc.perform(get("/api/vocabulary")).andExpect(jsonPath("$.items[*].lemma").value(contains("go", "market")));
		mvc.perform(get("/api/vocabulary?status=KNOWN")).andExpect(jsonPath("$.items[*].lemma").value(contains("market")));
		mvc.perform(get("/api/vocabulary?lemma=go&pos=VERB")).andExpect(jsonPath("$.items", hasSize(1)));
		mvc.perform(get("/api/vocabulary?lemma=go&pos=NOUN")).andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	void listsEverySentenceWithTheWordInAnyForm() throws Exception {
		analyzer.returns(sentence("They go."), sentence("We went home and she has gone.").word("went", "go", "VERB")
			.word("home", "home", "ADV")
			.word("gone", "go", "VERB"), sentence("Have a go.").word("go", "go", "NOUN"));
		addText(Map.of("content", "x", "note", "first"));
		analyzer.returns(sentence("He goes.").word("goes", "go", "VERB"));
		int newer = addText(Map.of("content", "y"));
		int id = read(save("go", "VERB", "đi"), "$.id");

		mvc.perform(get("/api/vocabulary/{id}/sentences", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*].text").value(contains("He goes.", "We went home and she has gone.")))
			.andExpect(jsonPath("$.items[0].textId").value(newer))
			.andExpect(jsonPath("$.items[1].note").value("first"))
			.andExpect(jsonPath("$.items[1].spans[*].start").value(contains(3, 25)))
			.andExpect(jsonPath("$.totalItems").value(2));
	}

	/** US-8 */
	@Test
	void aSavedWordStaysWhenItsTextIsDeleted() throws Exception {
		analyzer.returns(sentence("He goes.").word("goes", "go", "VERB"));
		int text = addText(Map.of("content", "He goes."));
		int id = read(save("go", "VERB", "đi"), "$.id");
		mvc.perform(delete("/api/texts/{id}", text)).andExpect(status().isNoContent());
		mvc.perform(get("/api/vocabulary/{id}", id)).andExpect(status().isOk());
		mvc.perform(get("/api/vocabulary/{id}/sentences", id)).andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	void deletesAWord() throws Exception {
		int id = read(save("go", "VERB", "đi"), "$.id");
		mvc.perform(delete("/api/vocabulary/{id}", id)).andExpect(status().isNoContent());
		mvc.perform(get("/api/vocabulary/{id}", id)).andExpect(status().isNotFound());
		mvc.perform(delete("/api/vocabulary/{id}", id)).andExpect(status().isNotFound());
	}

}
