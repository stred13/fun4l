package com.fun4l.langrot_backend;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-1 */
class AddTextTest extends IntegrationTest {

	@Test
	void savesTheTextAndShowsItsSentencesAndWords() throws Exception {
		analyzer.returns(sentence("It rains 😀 now.").word("rains", "rain", "VERB").word("now", "now", "ADV"),
				sentence("We went home.").word("went", "go", "VERB"));

		int id = read(send(post("/api/texts"),
				Map.of("content", "It rains 😀 now. We went home.", "note", "weather", "source", "a friend"))
			.andExpect(status().isCreated()), "$.id");

		getText(id).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ANALYZED"))
			.andExpect(jsonPath("$.language").value("en"))
			.andExpect(jsonPath("$.content").value("It rains 😀 now. We went home."))
			.andExpect(jsonPath("$.note").value("weather"))
			.andExpect(jsonPath("$.source").value("a friend"))
			.andExpect(jsonPath("$.sentences[*].text").value(
					contains("It rains 😀 now.", "We went home.")))
			// The emoji takes two UTF-16 units.
			.andExpect(jsonPath("$.sentences[0].words[1].start").value(12))
			.andExpect(jsonPath("$.sentences[0].words[1].end").value(15))
			.andExpect(jsonPath("$.sentences[1].words[0].lemma").value("go"));
		assertThat(jdbc.queryForList("SELECT lemmas || '|' || note FROM sentence ORDER BY position", String.class))
			.containsExactly("rain now|weather", "go|weather");
	}

	@Test
	void analyzesATextWithoutSavingIt() throws Exception {
		analyzer.returns(sentence("We went home.").word("went", "go", "VERB").rule("past-simple", "went"),
				sentence("It rains."));
		String[] parts = { "$.sentences[*].text", "$.sentences[*].words", "$.sentences[*].rules" };

		var preview = send(post("/api/texts/preview"), Map.of("content", "We went home. It rains."))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sentences[*].text").value(contains("We went home.", "It rains.")))
			.andExpect(jsonPath("$.sentences[0].words[0].lemma").value("go"))
			.andExpect(jsonPath("$.sentences[0].rules[*].ruleId").value(contains("past-simple")))
			.andExpect(jsonPath("$.sentences[0].rules[0].matches[0][0].start").value(3));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM text", Long.class)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM sentence", Long.class)).isZero();

		var saved = getText(addText(Map.of("content", "We went home. It rains.")));
		for (String part : parts) {
			assertThat(this.<Object>read(preview, part)).isEqualTo(read(saved, part));
		}
	}

	@Test
	void aPreviewExplainsWhatIsWrong() throws Exception {
		send(post("/api/texts/preview"), Map.of("content", " ")).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("content must not be blank"));
		send(post("/api/texts/preview"), Map.of("content", "a".repeat(10_001))).andExpect(status().isBadRequest());
		analyzer.fails(500);
		send(post("/api/texts/preview"), Map.of("content", "Hi.")).andExpect(status().isBadGateway());
		analyzer.stop();
		send(post("/api/texts/preview"), Map.of("content", "Hi.")).andExpect(status().isServiceUnavailable());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM text", Long.class)).isZero();
	}

	@Test
	void noteAndSourceAreOptional() throws Exception {
		send(post("/api/texts"), Map.of("content", "Hi.", "note", " ")).andExpect(status().isCreated())
			.andExpect(header().exists("Location"))
			.andExpect(jsonPath("$.note").value(nullValue()))
			.andExpect(jsonPath("$.source").value(nullValue()));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "  \n\t " })
	void rejectsBlankText(String blank) throws Exception {
		send(post("/api/texts"), Map.of("content", blank)).andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.detail").value("content must not be blank"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM text", Long.class)).isZero();
	}

	@Test
	void acceptsUpTo10000Characters() throws Exception {
		send(post("/api/texts"), Map.of("content", "a".repeat(10_000))).andExpect(status().isCreated());
		send(post("/api/texts"), Map.of("content", "a".repeat(10_001))).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(containsString("10,000")));
	}

	@Test
	void rejectsCharactersThatCannotBeStored() throws Exception {
		send(post("/api/texts"), Map.of("content", "a\u0000b")).andExpect(status().isBadRequest());
	}

	@Test
	void keepsTheTextWhenTheAnalyzerIsUnavailable() throws Exception {
		analyzer.stop();
		int id = addText(Map.of("content", "We went home."));
		getText(id).andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.sentences", hasSize(0)));

		mvc.perform(post("/api/texts/{id}/analyze", id))
			.andExpect(status().isServiceUnavailable())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"));

		analyzer.start();
		analyzer.returns(sentence("We went home.").word("went", "go", "VERB"));
		mvc.perform(post("/api/texts/{id}/analyze", id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ANALYZED"))
			.andExpect(jsonPath("$.sentences", hasSize(1)));
	}

	@Test
	void marksTheTextAsFailedWhenTheAnalyzerCannotProcessIt() throws Exception {
		analyzer.fails(500);
		int id = addText(Map.of("content", "We went home."));
		getText(id).andExpect(jsonPath("$.status").value("FAILED"));
	}

	@Test
	void aFailedNewAnalysisKeepsTheEarlierResult() throws Exception {
		analyzer.returns(sentence("We went home."));
		int id = addText(Map.of("content", "We went home."));
		analyzer.fails(500);
		mvc.perform(post("/api/texts/{id}/analyze", id)).andExpect(status().isBadGateway());
		getText(id).andExpect(jsonPath("$.status").value("ANALYZED")).andExpect(jsonPath("$.sentences", hasSize(1)));
	}

	@Test
	void listsTextsNewestFirstInPages() throws Exception {
		for (int i = 1; i <= 21; i++) {
			addText(Map.of("content", "Text " + i));
		}
		mvc.perform(get("/api/texts"))
			.andExpect(jsonPath("$.items", hasSize(20)))
			.andExpect(jsonPath("$.items[0].content").value("Text 21"))
			.andExpect(jsonPath("$.totalItems").value(21))
			.andExpect(jsonPath("$.totalPages").value(2));
		mvc.perform(get("/api/texts?page=1")).andExpect(jsonPath("$.items[0].content").value("Text 1"));
		mvc.perform(get("/api/texts?page=-1")).andExpect(status().isBadRequest());
	}

	@Test
	void anUnknownTextIsAProblemDetail() throws Exception {
		getText(999_999).andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.detail").value("There is no card with id 999999."));
	}

}
