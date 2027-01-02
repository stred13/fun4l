package com.fun4l.langrot_backend;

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
import org.junit.jupiter.params.provider.CsvSource;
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
		return mvc.perform(multipart("/api/texts/import").file(new MockMultipartFile("file", "notes.txt", "text/plain", file))
			.param("duplicates", duplicates));
	}

	private ResultActions upload(String notes, String duplicates) throws Exception {
		return upload(notes.getBytes(StandardCharsets.UTF_8), duplicates);
	}

	private ResultActions upload(String notes) throws Exception {
		return upload(notes, "SKIP");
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

	private String collectionOf(String content) {
		return jdbc.queryForObject("SELECT c.name FROM text t JOIN collection c ON c.id = t.collection_id WHERE t.content = ?",
				String.class, content);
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

	@AfterEach
	void onlyTheDefaultCollection() throws Exception {
		waitForAnalysis();
		jdbc.update("DELETE FROM text");
		jdbc.update("DELETE FROM collection WHERE NOT is_default");
	}

	@Test
	void importsEveryRowAndAnalyzesItInTheBackground() throws Exception {
		analyzer.returns(sentence("We went home.").word("went", "go", "VERB").rule("past-simple", "went"));
		String rows = IntStream.range(0, 300).mapToObj(i -> "Text " + i + "\tnote " + i + "\tbook\n")
			.collect(Collectors.joining());
		upload("#separator:tab\n#html:false\n#tags column:3\n" + rows).andExpect(counts(300, 0, 0, 0));
		assertThat(saved()).hasSize(300).startsWith("Text 0|note 0|book").endsWith("Text 299|note 299|book");

		waitForAnalysis();
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(0));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM text WHERE status = 'ANALYZED'", Long.class)).isEqualTo(300);
		mvc.perform(get("/api/search?q=go")).andExpect(jsonPath("$.sentences.totalItems").value(300));
	}

	@Test
	void readsAnExportOfNotesWithAllColumns() throws Exception {
		upload("""
				#separator:tab
				#html:false
				#guid column:1
				#notetype column:2
				#deck column:3
				#tags column:7
				a!1	Basic	English::Film	If I had known, I would have come.	câu điều kiện		film  unit-3
				b#2	Extra	Work	"She said ""hi"".
				Then she left."	two sentences	in the office	
				c	Basic	english::film	It rains.			
				""").andExpect(counts(3, 0, 0, 0))
			.andExpect(jsonPath("$.collections[*].name").value(contains("English::Film", "Work")))
			.andExpect(jsonPath("$.collections[*].added").value(contains(2, 1)));
		assertThat(saved()).containsExactly("If I had known, I would have come.|câu điều kiện|film, unit-3",
				"She said \"hi\".\nThen she left.|two sentences\nin the office|-", "It rains.|-|-");
		assertThat(collectionOf("It rains.")).isEqualTo("English::Film");
	}

	@Test
	void usesTheCollectionsThatIHaveAndTheOpenOneWithoutADeck() throws Exception {
		int film = read(send(post("/api/collections"), Map.of("name", "Film")), "$.id");
		String file = "#separator:tab\n#deck column:2\nOne.\tfilm\nTwo.\t\n";
		mvc.perform(multipart("/api/texts/import").file(new MockMultipartFile("file", file.getBytes(StandardCharsets.UTF_8))))
			.andExpect(counts(2, 0, 0, 0))
			.andExpect(jsonPath("$.collections[0].id").value(film));
		assertThat(collectionOf("One.")).isEqualTo("Film");
		assertThat(collectionOf("Two.")).isEqualTo("Default collection");
		// Nothing new, so no new collection.
		upload("#separator:tab\n#deck:Other\nOne.\tnote\n").andExpect(counts(0, 0, 1, 0))
			.andExpect(jsonPath("$.collections", hasSize(0)));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM collection WHERE language = 'en'", Long.class)).isEqualTo(2);
		upload("#separator:tab\n#deck:Other\nThree.\tnote\n").andExpect(counts(1, 0, 0, 0));
		assertThat(collectionOf("Three.")).isEqualTo("Other");
	}

	@Test
	void readsFilesWithoutAHeader() throws Exception {
		upload("\uFEFFHello, \"you\"\tnote\r\n\r\n# a comment\r\n\"#1 is\tthe best\"\t\r\nBye\r\n").andExpect(counts(3, 0, 0, 0));
		assertThat(saved()).containsExactly("Hello, \"you\"|note|-", "#1 is\tthe best|-|-", "Bye|-|-");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '/', value = { "Comma/,", "semicolon/;", "PIPE/|", "colon/:", "';'/;" })
	void readsOtherSeparatorsOfTheHeader(String name, String separator) throws Exception {
		upload("#Separator:" + name + "\n#tags: all\n#tags column:3\nIt rains.;trời mưa;film all\n".replace(";", separator))
			.andExpect(counts(1, 0, 0, 0));
		assertThat(saved()).containsExactly("It rains.|trời mưa|film, all");
	}

	@Test
	void clozeNotesAndSoundsBecomePlainText() throws Exception {
		upload("She {{c1::has {{c2::lived}}::tense}} {{c1::here::place}} {{c12::since}} 2019.[sound:a.mp3]\t{{c1::x}} {{y}}\n")
			.andExpect(counts(1, 0, 0, 0));
		assertThat(saved()).containsExactly("She has lived here since 2019.|x {{y}}|-");
	}

	@Test
	void skipsTextsThatExistInTheCollectionOrEarlierInTheFile() throws Exception {
		addText(Map.of("content", "It rains.\n", "note", "mine"));
		upload("It rains.\tother\nNew\tfirst\nNew\tsecond\n").andExpect(counts(1, 0, 2, 0));
		assertThat(saved()).containsExactly("It rains.\n|mine|-", "New|first|-");
	}

	@Test
	void updatesTheNoteAndSourceButKeepsCorrectionsAndEmptyCells() throws Exception {
		analyzer.returns(sentence("It rains."));
		int id = addText(Map.of("content", "It rains.", "note", "mine", "source", "old"));
		int sentenceId = read(getText(id), "$.sentences[0].id");
		send(post("/api/sentences/{id}/rules", sentenceId), Map.of("ruleId", "passive")).andExpect(status().isCreated());

		upload("#tags column:3\nIt rains.\t\tfilm\nNew\tn\ts\n", "UPDATE").andExpect(counts(1, 1, 0, 0));
		upload("It rains.\tbetter\n", "UPDATE").andExpect(counts(0, 1, 0, 0));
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
		upload("It rains.\ta\nIt rains.\tb\n", "ADD").andExpect(counts(2, 0, 0, 0));
		assertThat(saved()).containsExactly("It rains.|-|-", "It rains.|a|-", "It rains.|b|-");
	}

	@Test
	void listsNotesWithProblemsAndImportsTheOthers() throws Exception {
		upload("#separator:tab\n#deck column:3\n\"Good\none\"\t\n\tonly a note\n" + "a".repeat(10_001) + "\t\nBad deck\t\t"
				+ "d".repeat(101) + "\nGood two\t\n")
			.andExpect(counts(2, 0, 0, 3))
			.andExpect(jsonPath("$.problems[*].line").value(contains(5, 6, 7)))
			.andExpect(jsonPath("$.problems[0].message").value("The first field is empty."))
			.andExpect(jsonPath("$.problems[1].message").value(containsString("10,000")))
			.andExpect(jsonPath("$.problems[2].message").value(containsString("deck")));
		assertThat(saved()).containsExactly("Good\none|-|-", "Good two|-|-");
	}

	@Test
	void refusesFilesThatCannotBeRead() throws Exception {
		for (String empty : List.of("", "\n\n", "#separator:tab\n#html:false\n")) {
			refuses(empty.getBytes(StandardCharsets.UTF_8), "The file has no notes.");
		}
		refuses("#separator:tab\n#html:true\n<b>Hi</b>\t\n".getBytes(StandardCharsets.UTF_8), "without “Include HTML");
		refuses("text,note,source\nIt rains.,,\n".getBytes(StandardCharsets.UTF_8), "not a text file from Anki");
		refuses("PK\u0003\u0004".getBytes(StandardCharsets.UTF_8), "Anki package");
		refuses("Good\t\n\"Never closed\t\nNext\t\n".getBytes(StandardCharsets.UTF_8), "Line 2");
		refuses("café\t".getBytes(StandardCharsets.ISO_8859_1), "UTF-8");
		upload("Good\t", "SOMETHING").andExpect(status().isBadRequest());
		assertThat(saved()).isEmpty();
	}

	private void refuses(byte[] file, String reason) throws Exception {
		upload(file, "SKIP").andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(containsString(reason)));
	}

	@Test
	void keepsTheTextsWhenTheAnalyzerIsUnavailableAndAnalyzesThemLater() throws Exception {
		analyzer.stop();
		upload("One\t\nTwo\t\n").andExpect(counts(2, 0, 0, 0));
		waitForAnalysis();
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(2));

		analyzer.start();
		mvc.perform(post("/api/texts/pending/analyze")).andExpect(status().isAccepted());
		waitForAnalysis();
		mvc.perform(get("/api/texts/pending")).andExpect(jsonPath("$.pending").value(0));
	}

}
