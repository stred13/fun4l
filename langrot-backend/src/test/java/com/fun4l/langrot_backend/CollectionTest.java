package com.fun4l.langrot_backend;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-16 */
class CollectionTest extends IntegrationTest {

	private int defaultId;

	@BeforeEach
	@AfterEach
	void onlyTheDefaultCollection() {
		jdbc.update("DELETE FROM text");
		jdbc.update("DELETE FROM collection WHERE NOT is_default");
		jdbc.update("UPDATE collection SET name = 'Default collection'");
		defaultId = jdbc.queryForObject("SELECT id FROM collection WHERE language = 'en'", Integer.class);
	}

	private int add(String name) throws Exception {
		return read(send(post("/api/collections"), Map.of("name", name)).andExpect(status().isCreated()), "$.id");
	}

	private long textsIn(int collectionId) throws Exception {
		int listed = read(mvc.perform(get("/api/texts?collectionId=" + collectionId)), "$.totalItems");
		mvc.perform(get("/api/collections/{id}", collectionId)).andExpect(jsonPath("$.texts").value(listed));
		return listed;
	}

	@Test
	void aTextGoesIntoTheDefaultCollectionUnlessIChooseAnother() throws Exception {
		int work = add(" Work ");
		add("film");
		mvc.perform(get("/api/collections"))
			.andExpect(jsonPath("$[*].name").value(contains("Default collection", "film", "Work")))
			.andExpect(jsonPath("$[*].isDefault").value(contains(true, false, false)));
		int first = addText(Map.of("content", "It rains."));
		int second = addText(Map.of("content", "It snows.", "collectionId", work));
		getText(first).andExpect(jsonPath("$.collection.name").value("Default collection"));
		getText(second).andExpect(jsonPath("$.collection.id").value(work));
		assertThat(textsIn(defaultId)).isOne();
		assertThat(textsIn(work)).isOne();
		mvc.perform(get("/api/texts")).andExpect(jsonPath("$.totalItems").value(2));
		send(post("/api/texts"), Map.of("content", "Hi.", "collectionId", 0)).andExpect(status().isNotFound());
	}

	@Test
	void importedAndLongTextsGoIntoTheChosenCollection() throws Exception {
		int work = add("Work");
		var file = new MockMultipartFile("file", "a.txt", "text/plain", "One.\t\nTwo.\t".getBytes(StandardCharsets.UTF_8));
		mvc.perform(multipart("/api/texts/import").file(file).param("collectionId", "" + work)).andExpect(status().isOk());
		assertThat(textsIn(work)).isEqualTo(2);
		// A text that I already have stays where it is.
		mvc.perform(multipart("/api/texts/import").file(file)).andExpect(jsonPath("$.skipped").value(2));
		assertThat(textsIn(defaultId)).isZero();
		send(post("/api/texts/parts"), Map.of("content", "It rains. ".repeat(1500), "collectionId", work))
			.andExpect(status().isCreated());
		assertThat(textsIn(work)).isEqualTo(4);
	}

	@Test
	void movesATextWithoutANewAnalysis() throws Exception {
		int work = add("Work");
		int text = addText(Map.of("content", "It rains.", "note", "weather"));
		int calls = analyzer.calls();
		send(patch("/api/texts/{id}", text), Map.of("collectionId", work))
			.andExpect(jsonPath("$.collection.name").value("Work"))
			.andExpect(jsonPath("$.note").value("weather"));
		assertThat(analyzer.calls()).isEqualTo(calls);
		send(patch("/api/texts/{id}", text), Map.of("note", "")).andExpect(jsonPath("$.collection.name").value("Work"));
		send(patch("/api/texts/{id}", text), Map.of("collectionId", 0)).andExpect(status().isNotFound());
	}

	@Test
	void aNameIsUsedOnce() throws Exception {
		int work = add("Work");
		send(post("/api/collections"), Map.of("name", "work ")).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("You already have a collection “work”."));
		send(post("/api/collections"), Map.of("name", " ")).andExpect(status().isBadRequest());
		send(patch("/api/collections/{id}", work), Map.of("name", "default collection")).andExpect(status().isConflict());
		send(patch("/api/collections/{id}", work), Map.of("name", "WORK")).andExpect(jsonPath("$.name").value("WORK"));
		send(patch("/api/collections/{id}", defaultId), Map.of("name", "Mixed")).andExpect(jsonPath("$.name").value("Mixed"));
		send(patch("/api/collections/0"), Map.of("name", "x")).andExpect(status().isNotFound());
	}

	@Test
	void deletingACollectionKeepsOrDeletesItsTexts() throws Exception {
		int work = add("Work");
		int film = add("Film");
		addText(Map.of("content", "Kept.", "collectionId", work));
		int lost = addText(Map.of("content", "Lost.", "collectionId", film));
		mvc.perform(delete("/api/collections/{id}", work)).andExpect(status().isNoContent());
		assertThat(textsIn(defaultId)).isOne();
		mvc.perform(delete("/api/collections/{id}?texts=DELETE", film)).andExpect(status().isNoContent());
		getText(lost).andExpect(status().isNotFound());
		assertThat(textsIn(defaultId)).isOne();
		mvc.perform(get("/api/collections")).andExpect(jsonPath("$", hasSize(1)));
		mvc.perform(delete("/api/collections/{id}?texts=DELETE", defaultId)).andExpect(status().isConflict());
		mvc.perform(delete("/api/collections/{id}", work)).andExpect(status().isNotFound());
		assertThat(textsIn(defaultId)).isOne();
	}

}
