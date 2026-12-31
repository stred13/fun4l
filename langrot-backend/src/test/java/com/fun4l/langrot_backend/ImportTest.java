package com.fun4l.langrot_backend;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-9 */
class ImportTest extends IntegrationTest {

	private ResultActions upload(byte[] file, String duplicates) throws Exception {
		return mvc.perform(multipart("/api/texts/import").file(new MockMultipartFile("file", "texts.csv", "text/csv", file))
			.param("duplicates", duplicates));
	}

	private ResultActions upload(String csv, String duplicates) throws Exception {
		return upload(csv.getBytes(StandardCharsets.UTF_8), duplicates);
	}

	private ResultActions upload(String csv) throws Exception {
		return upload(csv, "SKIP");
	}

	private static ResultMatcher counts(int added, int updated, int skipped,
			int problems) {
		return result -> {
			status().isOk().match(result);
			jsonPath("$.added").value(added).match(result);
			jsonPath("$.updated").value(updated).match(result);
			jsonPath("$.skipped").value(skipped).match(result);
			jsonPath("$.problems", hasSize(problems)).match(result);
		};
	}

	/** Each saved text as "content|note|source", in the order of the file. */
	private List<String> saved() {
		return jdbc.queryForList("SELECT concat_ws('|', content, coalesce(note, '-'), coalesce(source, '-')) FROM text ORDER BY id",
				String.class);
	}

	/** The background work must not reach into the next test. */
	@AfterEach
	void waitForAnalysis() throws Exception {
		Instant end = Instant.now().plus(Duration.ofSeconds(20));
		while (Boolean.TRUE.equals(read(mvc.perform(get("/api/texts/pending")), "$.running"))) {
			assertThat(Instant.now()).as("the analysis is still running").isBefore(end);
			Thread.sleep(20);
		}
	}

	@Test
	void importsEveryRowAndAnalyzesItInTheBackground() throws Exception {
		analyzer.returns(sentence("We went home.").word("went", "go", "VERB").rule("past-simple", "went"));
		String rows = IntStream.range(0, 300).mapToObj(i -> "Text " + i + ",note " + i + ",book\n")
			.collect(Collectors.joining());
		upload("text,note,source\n" + rows).andExpect(counts(300, 0, 0, 0));
		assertThat(saved()).hasSize(300).startsWith("Text 0|note 0|book").endsWith("Text 299|note 299|book");

		waitForAnalysis();
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(0));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM text WHERE status = 'ANALYZED'", Long.class)).isEqualTo(300);
		mvc.perform(get("/api/search?q=go")).andExpect(jsonPath("$.sentences.totalItems").value(300));
	}

	@Test
	void readsTheFormatOfSpreadsheets() throws Exception {
		upload("""
				"Hello, she said ""hi"".",câu điều kiện,a film
				"Two
				lines",,
				Only a text
				He said "no" twice,a

				 Spaces around ,b ,c\s
				""".replace("\n", "\r\n")).andExpect(counts(5, 0, 0, 0));
		assertThat(saved()).containsExactly("Hello, she said \"hi\".|câu điều kiện|a film", "Two\nlines|-|-",
				"Only a text|-|-", "He said \"no\" twice|a|-", "Spaces around|b|c");
	}

	@ParameterizedTest
	@ValueSource(strings = { ";", "\t" })
	void acceptsOtherSeparatorsWhenEveryRowHasThem(String separator) throws Exception {
		upload("Hello, you;note;source\nBye;;\n".replace(";", separator)).andExpect(counts(2, 0, 0, 0));
		assertThat(saved()).containsExactly("Hello, you|note|source", "Bye|-|-");
	}

	@Test
	void commasInASentenceNeedNoQuotes() throws Exception {
		upload("""
				text,note,source
				If I had known, I would have come.,third conditional,a film
				Hello, world
				I came, I saw, I won.
				Well, yes.,short, but useful,a friend
				It cost 1,000 euros, not 12,500.,numbers,
				He said, "Go home, now", and left.,quote,book
				No,space,here,note,source
				It rains., ,film
				"In quotes, too","a, b",c
				""").andExpect(counts(9, 0, 0, 0));
		assertThat(saved()).containsExactly("If I had known, I would have come.|third conditional|a film",
				"Hello, world|-|-", "I came, I saw, I won.|-|-", "Well, yes.|short, but useful|a friend",
				"It cost 1,000 euros, not 12,500.|numbers|-", "He said, \"Go home, now\", and left.|quote|book",
				"No,space,here|note|source", "It rains.|-|film", "In quotes, too|a, b|c");
	}

	@Test
	void spacesInTheHeaderMeanSpacesBetweenTheColumns() throws Exception {
		upload("text, note, source\nIt rains., weather, film\n\"Hello, you\", greeting, friend\n")
			.andExpect(counts(2, 0, 0, 0));
		assertThat(saved()).containsExactly("It rains.|weather|film", "Hello, you|greeting|friend");
	}

	@Test
	void aSemicolonInASentenceIsNotASeparator() throws Exception {
		upload("I came; I saw; I won\nIt rains,note\n").andExpect(counts(2, 0, 0, 0));
		assertThat(saved()).containsExactly("I came; I saw; I won|-|-", "It rains|note|-");
	}

	@ParameterizedTest
	@ValueSource(strings = { "UTF-8", "UTF-16LE", "UTF-16BE" })
	void understandsTheMarkAtTheStartOfAFile(String charset) throws Exception {
		upload("\uFEFFtext,note,source\nIt rains,trời mưa,x".getBytes(Charset.forName(charset)), "SKIP")
			.andExpect(counts(1, 0, 0, 0));
		assertThat(saved()).containsExactly("It rains|trời mưa|x");
	}

	@Test
	void skipsTextsThatExistInTheCollectionOrEarlierInTheFile() throws Exception {
		addText(Map.of("content", "It rains.\n", "note", "mine"));
		upload("It rains.,other,film\nNew,first,\nNew,second,\n").andExpect(counts(1, 0, 2, 0));
		assertThat(saved()).containsExactly("It rains.\n|mine|-", "New|first|-");
	}

	@Test
	void updatesTheNoteAndSourceButKeepsCorrectionsAndEmptyCells() throws Exception {
		analyzer.returns(sentence("It rains."));
		int id = addText(Map.of("content", "It rains.", "note", "mine", "source", "old"));
		int sentenceId = read(getText(id), "$.sentences[0].id");
		send(post("/api/sentences/{id}/rules", sentenceId), Map.of("ruleId", "passive")).andExpect(status().isCreated());

		upload("It rains.,,film\nNew,n,s\n", "UPDATE").andExpect(counts(1, 1, 0, 0));
		upload("It rains.,better,\n", "UPDATE").andExpect(counts(0, 1, 0, 0));
		getText(id).andExpect(jsonPath("$.note").value("better"))
			.andExpect(jsonPath("$.source").value("film"))
			.andExpect(jsonPath("$.status").value("ANALYZED"))
			.andExpect(jsonPath("$.sentences[0].rules[*].ruleId").value(contains("passive")));
		assertThat(jdbc.queryForList("SELECT note FROM sentence WHERE text_id = ?", String.class, id))
			.containsExactly("better");
	}

	@Test
	void addsTextsAgain() throws Exception {
		addText(Map.of("content", "It rains."));
		upload("It rains.,a,\nIt rains.,b,\n", "ADD").andExpect(counts(2, 0, 0, 0));
		assertThat(saved()).containsExactly("It rains.|-|-", "It rains.|a|-", "It rains.|b|-");
	}

	@Test
	void listsRowsWithProblemsAndImportsTheOthers() throws Exception {
		upload("text,note,source\nGood one,,\n,only a note,\n\"Hello, you\",there,my,friend\n\n\"Hi\" there,,\n" + "a".repeat(10_001)
				+ ",,\nGood two,,\n")
			.andExpect(counts(2, 0, 0, 4))
			.andExpect(jsonPath("$.problems[*].row").value(contains(3, 4, 6, 7)))
			.andExpect(jsonPath("$.problems[0].message").value("The text is empty."))
			.andExpect(jsonPath("$.problems[1].message").value(containsString("double quotes")))
			.andExpect(jsonPath("$.problems[3].message").value(containsString("10,000")));
		assertThat(saved()).containsExactly("Good one|-|-", "Good two|-|-");
	}

	@Test
	void refusesFilesThatCannotBeRead() throws Exception {
		for (String empty : List.of("", "\n\n", "text,note,source\n")) {
			upload(empty).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("The file has no texts."));
		}
		upload("Good,,\n\"Never closed,,\nNext,,\n").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(containsString("Row 2")));
		upload("café".getBytes(StandardCharsets.ISO_8859_1), "SKIP").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(containsString("UTF-8")));
		upload("Good,,", "SOMETHING").andExpect(status().isBadRequest());
		assertThat(saved()).isEmpty();
	}

	@Test
	void keepsTheTextsWhenTheAnalyzerIsUnavailableAndAnalyzesThemLater() throws Exception {
		analyzer.stop();
		upload("One,,\nTwo,,\n").andExpect(counts(2, 0, 0, 0));
		waitForAnalysis();
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(2));

		analyzer.start();
		mvc.perform(post("/api/texts/pending/analyze")).andExpect(status().isAccepted());
		waitForAnalysis();
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(0));
	}

}
