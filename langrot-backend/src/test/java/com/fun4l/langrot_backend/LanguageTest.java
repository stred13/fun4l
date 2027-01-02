package com.fun4l.langrot_backend;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import com.fun4l.langrot_backend.FakeAnalyzer.Sentence;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-17 and US-18 */
class LanguageTest extends IntegrationTest {

	private int german;

	@BeforeEach
	@AfterEach
	void onlyTheDefaultCollections() {
		jdbc.update("DELETE FROM text");
		jdbc.update("DELETE FROM vocabulary");
		jdbc.update("DELETE FROM collection WHERE NOT is_default");
		german = jdbc.queryForObject("SELECT id FROM collection WHERE language = 'de'", Integer.class);
	}

	private int add(String language, Sentence sentence, String content) throws Exception {
		analyzer.returns(sentence);
		return addText(Map.of("content", content, "language", language));
	}

	private int addAufstehen() throws Exception {
		return add("de", sentence("Ich stehe um sechs Uhr auf.").word("Ich", "ich", "PRON")
			.word("stehe", "aufstehen", "VERB")
			.word("um", "um", "ADP")
			.word("sechs", "sechs", "NUM")
			.word("Uhr", "Uhr", "NOUN")
			.word("auf", "aufstehen", "VERB")
			.rule("de-praesens", "stehe")
			.rule("de-separable-verb", "stehe", "auf"), "Ich stehe um sechs Uhr auf.");
	}

	private List<String> sentencesWith(String words, String language) throws Exception {
		return read(mvc.perform(get("/api/graph").param("words", words).param("language", language)),
				"$.nodes[?(@.type == 'SENTENCE')].label");
	}

	@Test
	void aTextGetsTheLanguageOfItsCollection() throws Exception {
		int lieder = read(send(post("/api/collections"), Map.of("name", "Lieder", "language", "de"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.language").value("de")), "$.id");
		getText(addText(Map.of("content", "Es regnet.", "collectionId", lieder))).andExpect(jsonPath("$.language").value("de"));
		assertThat(analyzer.language()).isEqualTo("de");
		getText(addText(Map.of("content", "Es schneit.", "language", "de")))
			.andExpect(jsonPath("$.collection.id").value(german));
		getText(addText(Map.of("content", "It rains."))).andExpect(jsonPath("$.language").value("en"));
		assertThat(analyzer.language()).isEqualTo("en");

		send(post("/api/texts/parts"), Map.of("content", "Es regnet. ".repeat(1200), "collectionId", lieder))
			.andExpect(status().isCreated());
		var file = new MockMultipartFile("file", "a.txt", "text/plain",
				"#deck column:3\nIt rains.\t\tlieder\n".getBytes(StandardCharsets.UTF_8));
		// The same words in an English card are no duplicate, and the deck is found in this language.
		mvc.perform(multipart("/api/texts/import").file(file).param("collectionId", "" + german))
			.andExpect(jsonPath("$.added").value(1))
			.andExpect(jsonPath("$.collections[0].id").value(lieder));
		mvc.perform(get("/api/texts?language=de")).andExpect(jsonPath("$.totalItems").value(5));
		mvc.perform(get("/api/texts")).andExpect(jsonPath("$.items[*].content").value(contains("It rains.")));
		send(post("/api/texts"), Map.of("content", "Hi.", "language", "en", "collectionId", lieder))
			.andExpect(status().isBadRequest());
	}

	@Test
	void thePreviewUsesTheChosenLanguage() throws Exception {
		send(post("/api/texts/preview"), Map.of("content", "Es regnet.", "language", "de")).andExpect(status().isOk());
		assertThat(analyzer.language()).isEqualTo("de");
		send(post("/api/texts/preview"), Map.of("content", "Sataa.", "language", "fi")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("language must be en or de"));
		mvc.perform(get("/api/texts?language=fi")).andExpect(status().isBadRequest());
	}

	@Test
	void eachLanguageHasItsOwnCollections() throws Exception {
		int film = read(send(post("/api/collections"), Map.of("name", "Film", "language", "de")), "$.id");
		int englishFilm = read(send(post("/api/collections"), Map.of("name", "Film")).andExpect(status().isCreated()), "$.id");
		send(post("/api/collections"), Map.of("name", "film", "language", "de")).andExpect(status().isConflict());
		mvc.perform(get("/api/collections?language=de"))
			.andExpect(jsonPath("$[*].id").value(contains(german, film)))
			.andExpect(jsonPath("$[*].isDefault").value(contains(true, false)));
		mvc.perform(get("/api/collections")).andExpect(jsonPath("$", hasSize(2)));

		int text = addText(Map.of("content", "Kurz.", "collectionId", film));
		send(patch("/api/texts/{id}", text), Map.of("collectionId", englishFilm)).andExpect(status().isBadRequest());
		mvc.perform(delete("/api/collections/{id}", film)).andExpect(status().isNoContent());
		getText(text).andExpect(jsonPath("$.collection.id").value(german));
		mvc.perform(delete("/api/collections/{id}", german)).andExpect(status().isConflict());
	}

	@Test
	void waitingTextsAreCountedForTheLanguage() throws Exception {
		analyzer.stop();
		addText(Map.of("content", "Es regnet.", "language", "de"));
		mvc.perform(get("/api/texts/pending?language=de")).andExpect(jsonPath("$.pending").value(1));
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(0));
	}

	@Test
	void rulesOfTheOtherLanguageAreNotMixedIn() throws Exception {
		int id = addAufstehen();
		mvc.perform(get("/api/rules?language=de"))
			.andExpect(jsonPath("$", hasSize(50)))
			.andExpect(jsonPath("$[*].id").value(everyItem(startsWith("de-"))))
			.andExpect(jsonPath("$[?(@.id == 'de-separable-verb')].exampleCount").value(contains(1)));
		mvc.perform(get("/api/rules/de-praesens")).andExpect(jsonPath("$.language").value("de"));
		mvc.perform(get("/api/rules/de-praesens/sentences")).andExpect(jsonPath("$.totalItems").value(1));

		int sentence = read(getText(id), "$.sentences[0].id");
		send(post("/api/sentences/{id}/rules", sentence), Map.of("ruleId", "passive")).andExpect(status().isBadRequest());
		send(post("/api/sentences/{id}/rules", sentence), Map.of("ruleId", "de-inversion")).andExpect(status().isCreated());
	}

	/** "War" and "die" are words of both languages. */
	@Test
	void searchStaysInTheLanguage() throws Exception {
		add("de", sentence("Es war kalt.").word("war", "sein", "AUX").rule("de-praeteritum", "war"), "Es war kalt.");
		add("de", sentence("Ich bin müde.").word("bin", "sein", "AUX"), "Ich bin müde.");
		add("en", sentence("The war is over.").word("war", "war", "NOUN"), "The war is over.");
		mvc.perform(get("/api/search?q=war&language=de"))
			.andExpect(jsonPath("$.sentences.items[*].text").value(contains("Es war kalt.", "Ich bin müde.")));
		mvc.perform(get("/api/search?q=war"))
			.andExpect(jsonPath("$.sentences.items[*].text").value(contains("The war is over.")))
			.andExpect(jsonPath("$.rules[?(@.id =~ /de-.*/)]").value(empty()));
		mvc.perform(get("/api/search?q=kalt")).andExpect(jsonPath("$.sentences.totalItems").value(0));
		mvc.perform(get("/api/search?q=kallt")).andExpect(jsonPath("$.sentences.totalItems").value(0));
		mvc.perform(get("/api/search?q=passive&language=de"))
			.andExpect(jsonPath("$.rules[*].id").value(everyItem(startsWith("de-"))));
		mvc.perform(get("/api/search?q=war&language=de&ruleId=de-praeteritum"))
			.andExpect(jsonPath("$.sentences.totalItems").value(1));
	}

	@ParameterizedTest
	@CsvSource({ "strasse, Die Straße ist lang.", "Straße, Die Straße ist lang.", "tur, Die Tür ist zu.",
			"gehen, Sie ging weg.", "ging, Wir gehen jetzt." })
	void searchFindsGermanLettersAndForms(String query, String expected) throws Exception {
		add("de", sentence("Die Straße ist lang.").word("Straße", "Straße", "NOUN"), "a");
		add("de", sentence("Die Tür ist zu.").word("Tür", "Tür", "NOUN"), "b");
		add("de", sentence("Sie ging weg.").word("ging", "gehen", "VERB"), "c");
		add("de", sentence("Wir gehen jetzt.").word("gehen", "gehen", "VERB"), "d");
		List<String> found = read(mvc.perform(get("/api/search").param("q", query).param("language", "de")),
				"$.sentences.items[*].text");
		assertThat(found).contains(expected).hasSize(query.contains("g") ? 2 : 1);
	}

	@Test
	void theWordPageOfASeparableVerbHasBothParts() throws Exception {
		addAufstehen();
		add("en", sentence("Uhr is a band.").word("Uhr", "Uhr", "NOUN"), "Uhr is a band.");
		int verb = read(send(post("/api/vocabulary"),
				Map.of("lemma", "aufstehen", "pos", "VERB", "meaningEn", "get up", "language", "de")), "$.id");
		mvc.perform(get("/api/vocabulary/{id}/sentences", verb))
			.andExpect(jsonPath("$.items[0].text").value("Ich stehe um sechs Uhr auf."))
			.andExpect(jsonPath("$.items[0].spans[*].start").value(contains(4, 23)));
		int noun = read(send(post("/api/vocabulary"),
				Map.of("lemma", "Uhr", "pos", "NOUN", "meaningEn", "die, clock", "language", "de")), "$.id");
		mvc.perform(get("/api/vocabulary/{id}", noun))
			.andExpect(jsonPath("$.lemma").value("Uhr"))
			.andExpect(jsonPath("$.language").value("de"));
		mvc.perform(get("/api/vocabulary/{id}/sentences", noun)).andExpect(jsonPath("$.totalItems").value(1));
		mvc.perform(get("/api/vocabulary?language=de")).andExpect(jsonPath("$.totalItems").value(2));
		mvc.perform(get("/api/vocabulary")).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(get("/api/search?q=clock&language=de")).andExpect(jsonPath("$.vocabulary", hasSize(1)));
		mvc.perform(get("/api/search?q=clock")).andExpect(jsonPath("$.vocabulary", hasSize(0)));
	}

	@Test
	void theGraphStaysInTheLanguage() throws Exception {
		int id = addAufstehen();
		int sentence = read(getText(id), "$.sentences[0].id");
		add("en", sentence("The war is over.").word("war", "war", "NOUN").rule("present-simple", "is"), "x");
		mvc.perform(get("/api/graph/sentences?language=de"))
			.andExpect(jsonPath("$.language").value("de"))
			.andExpect(jsonPath("$.nodes[*].label").value(contains("Ich stehe um sechs Uhr auf.")));
		mvc.perform(get("/api/graph/sentences"))
			.andExpect(jsonPath("$.nodes[*].label").value(contains("The war is over.")));
		// Links without a language.
		mvc.perform(get("/api/graph/sentences?rule=de-praesens")).andExpect(jsonPath("$.language").value("de"));
		mvc.perform(get("/api/graph?sentenceId=" + sentence)).andExpect(jsonPath("$.language").value("de"));
		mvc.perform(get("/api/graph?ruleId=de-praesens")).andExpect(jsonPath("$.language").value("de"));
		assertThat(sentencesWith("aufstehen", "de")).hasSize(1);
		assertThat(sentencesWith("aufstehen", "en")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "eine Entscheidung treffen", "der Entscheidung treffen", "Entscheidung getroffen",
			"treffen Entscheidung" })
	void aGermanPhraseMayHaveEightWordsBetween(String phrase) throws Exception {
		String near = "Die Entscheidung haben wir gestern nach langem Streit endlich gemeinsam getroffen.";
		add("de", words(near), near);
		String far = "Die Entscheidung haben wir gestern nach sehr langem Streit endlich alle gemeinsam getroffen.";
		add("de", words(far), far);
		assertThat(sentencesWith(phrase, "de")).containsExactly(near);
	}

	private static Sentence words(String text) {
		Sentence sentence = sentence(text);
		for (String word : text.replace(".", "").split(" ")) {
			sentence.word(word, switch (word) {
				case "getroffen" -> "treffen";
				case "Die" -> "der";
				default -> word;
			}, "X");
		}
		return sentence;
	}

	@Test
	void theGraphFindsSichInEveryForm() throws Exception {
		add("de", sentence("Ich freue mich auf morgen.").word("freue", "freuen", "VERB")
			.word("mich", "ich", "PRON")
			.word("auf", "auf", "ADP"), "Ich freue mich auf morgen.");
		assertThat(sentencesWith("sich freuen auf", "de")).containsExactly("Ich freue mich auf morgen.");
	}

}
