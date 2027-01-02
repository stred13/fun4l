package com.fun4l.langrot_backend;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.sun.net.httpserver.HttpServer;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-14. A small server takes the place of the websites. */
class LibraryTest extends IntegrationTest {

	private static final String TAGS = "/eng/eng_tags.tsv.bz2";

	private static final String SENTENCES = "/eng/eng_sentences.tsv.bz2";

	private static final String DIALOGUES = "/data.zip";

	private static final Map<String, byte[]> files = new ConcurrentHashMap<>();

	private static HttpServer website;

	@DynamicPropertySource
	static void websites(DynamicPropertyRegistry properties) {
		properties.add("langrot.library.tatoeba-url", LibraryTest::address);
		properties.add("langrot.library.dailydialog-url", () -> address() + DIALOGUES);
	}

	private static String address() {
		return "http://127.0.0.1:" + website.getAddress().getPort();
	}

	@BeforeAll
	static void startWebsite() throws IOException {
		website = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		website.createContext("/", exchange -> {
			byte[] file = files.get(exchange.getRequestURI().getPath());
			exchange.sendResponseHeaders(file == null ? 404 : 200, file == null ? -1 : file.length);
			if (file != null) {
				exchange.getResponseBody().write(file);
			}
			exchange.close();
		});
		website.start();
	}

	@AfterAll
	static void stopWebsite() {
		website.stop(0);
	}

	@BeforeEach
	void emptyLibrary() {
		jdbc.update("DELETE FROM library_item");
		files.clear();
	}

	@AfterEach
	void waitUntilIdle() throws Exception {
		Instant end = Instant.now().plus(Duration.ofSeconds(20));
		while (true) {
			ResultActions library = mvc.perform(get("/api/library"));
			var states = new ArrayList<String>(read(library, "$.sources[*].state"));
			states.addAll(read(mvc.perform(get("/api/library?language=de")), "$.sources[*].state"));
			if (!states.contains("DOWNLOADING") && Boolean.FALSE.equals(read(library, "$.analyzing"))) {
				return;
			}
			assertThat(Instant.now()).as("the library is still busy").isBefore(end);
			Thread.sleep(20);
		}
	}

	private interface Writer {

		void write(OutputStream out) throws IOException;

	}

	private static byte[] bytes(Writer writer) throws IOException {
		var bytes = new ByteArrayOutputStream();
		writer.write(bytes);
		return bytes.toByteArray();
	}

	private static byte[] bzip2(String text) throws IOException {
		return bytes(bytes -> {
			try (var out = new BZip2CompressorOutputStream(bytes)) {
				out.write(text.getBytes(StandardCharsets.UTF_8));
			}
		});
	}

	/** Each row is "id|text". */
	private static void tatoebaHas(String tags, String... rows) throws IOException {
		files.put(TAGS, bzip2(tags));
		files.put(SENTENCES, bzip2(String.join("\n", rows).replace("|", "\teng\t") + "\n"));
	}

	private static void germanTatoebaHas(String tags, String... rows) throws IOException {
		files.put("/deu/deu_tags.tsv.bz2", bzip2(tags));
		files.put("/deu/deu_sentences.tsv.bz2", bzip2(String.join("\n", rows).replace("|", "\tdeu\t") + "\n"));
	}

	private void dailyDialogHas(Object... dialogues) throws IOException {
		byte[] content = json.writeValueAsBytes(dialogues);
		files.put(DIALOGUES, bytes(bytes -> {
			try (var out = new ZipOutputStream(bytes)) {
				out.putNextEntry(new ZipEntry("data/dialogues.json"));
				out.write(content);
			}
		}));
	}

	private static Map<String, Object> dialogue(String id, String topic, String... turns) {
		return Map.of("original_id", id, "data_split", "train", "domains", List.of(topic), "turns",
				List.of(turns).stream().map(turn -> Map.of("utterance", turn, "speaker", "user")).toList());
	}

	private void load(String source) throws Exception {
		mvc.perform(post("/api/library/sources/{id}", source)).andExpect(status().isAccepted());
		waitUntilIdle();
	}

	/** The items as "topic: content". */
	private List<String> items() {
		return jdbc.queryForList("SELECT topic || ': ' || content FROM library_item ORDER BY topic, external_id", String.class);
	}

	@Test
	void getsSentencesWithATopicFromTheirTagsOrWords() throws Exception {
		tatoebaHas("""
				1\thotel
				2\trestaurant
				2\tpublic transport
				3\tvulgar
				4\t@change
				5\tpresent simple
				""", "1|I have a reservation.", "2|We ate on the train.", "3|The train is so damn late.",
				"4|The train are very late.", "5|My doctor is never late.", "6|The doctor took the train.",
				"7|This has no topic at all.", "8|Naked people took the bus.", "9|A short bus.",
				"10|The bus " + "was very ".repeat(20) + "late.", "11|Is that fiancé of yours here?");
		load("tatoeba");
		assertThat(items()).containsExactly("health: My doctor is never late.",
				"relationships: Is that fiancé of yours here?", "travel: I have a reservation.");
		mvc.perform(get("/api/library"))
			.andExpect(jsonPath("$.sources[*].id").value(contains("tatoeba", "dailydialog")))
			.andExpect(jsonPath("$.sources[*].state").value(contains("READY", "EMPTY")))
			.andExpect(jsonPath("$.sources[0].items").value(3))
			.andExpect(jsonPath("$.topics", hasSize(13)))
			.andExpect(jsonPath("$.waiting").value(0));
	}

	@Test
	void takesTheSameNumberForEachTopicAndTaggedSentencesFirst() throws Exception {
		var rows = new String[2000];
		for (int i = 0; i < rows.length; i++) {
			rows[i] = (i + 1) + "|We waited for train number " + i + ".";
		}
		rows[1234] = "1235|Turn left at the corner.";
		tatoebaHas("1235\tdirections\n", rows);
		// The analysis does not matter here and would take long.
		analyzer.stop();
		load("tatoeba");
		assertThat(items()).hasSize(1540).contains("travel: Turn left at the corner.");
	}

	@Test
	void getsEveryConversationOnce() throws Exception {
		dailyDialogHas(dialogue("train-0", "Tourism", "Where is it ?", " I'Ve no  idea. "),
				dialogue("train-1", "Work", "Where is it?", "I've no idea."), dialogue("test-0", "Health", "I am ill.", "Oh."));
		load("dailydialog");
		assertThat(items()).containsExactly("health: I am ill.\n\nOh.", "travel: Where is it?\n\nI've no idea.");
		load("dailydialog");
		assertThat(items()).hasSize(2);
	}

	@Test
	void aFailedDownloadSavesNothingAndCanBeRepeated() throws Exception {
		tatoebaHas("", "1|The train is late again.");
		byte[] sentences = files.remove(SENTENCES);
		load("tatoeba");
		mvc.perform(get("/api/library")).andExpect(jsonPath("$.sources[0].state").value("FAILED"));

		files.put(SENTENCES, new byte[] { 1, 2, 3 });
		load("tatoeba");
		mvc.perform(get("/api/library")).andExpect(jsonPath("$.sources[0].state").value("FAILED"));
		assertThat(items()).isEmpty();

		files.put(SENTENCES, sentences);
		load("tatoeba");
		mvc.perform(get("/api/library")).andExpect(jsonPath("$.sources[0].state").value("READY"));
		assertThat(items()).hasSize(1);
		mvc.perform(post("/api/library/sources/youtube")).andExpect(status().isNotFound());
	}

	@Test
	void filtersByTypeTopicAndRule() throws Exception {
		analyzer.returns(sentence("It was sold.").rule("passive", "was", "sold").rule("unknown-rule", "It"));
		tatoebaHas("", "1|The train was sold.", "2|The doctor was called.");
		load("tatoeba");
		analyzer.returns(sentence("It rains."));
		dailyDialogHas(dialogue("train-0", "Tourism", "Where is the bus?", "Over there."));
		load("dailydialog");

		mvc.perform(get("/api/library/items")).andExpect(jsonPath("$.totalItems").value(3));
		mvc.perform(get("/api/library/items?topic=travel")).andExpect(jsonPath("$.totalItems").value(2));
		mvc.perform(get("/api/library/items?ruleId=passive")).andExpect(jsonPath("$.totalItems").value(2));
		mvc.perform(get("/api/library/items?type=CONVERSATION&ruleId=passive")).andExpect(jsonPath("$.items", hasSize(0)));
		mvc.perform(get("/api/library/items?type=SENTENCE&topic=travel&ruleId=passive"))
			.andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items[0].content").value("The train was sold."))
			.andExpect(jsonPath("$.items[0].sourceUrl").value("https://tatoeba.org/en/sentences/show/1"))
			.andExpect(jsonPath("$.items[0].rules[*].id").value(contains("passive")));
		mvc.perform(get("/api/library/items?type=MOVIE")).andExpect(status().isBadRequest());
	}

	/** US-15 */
	@Test
	void findsPhrasesInAnyForm() throws Exception {
		String turns = "Do you smoke?\n\nNo, I gave it up.";
		analyzer.returns(sentence("Do you smoke?").word("smoke", "smoke", "VERB"),
				sentence("No, I gave it up.").word("No", "no", "INTJ").word("I", "I", "PRON").word("gave", "give", "VERB")
					.word("it", "it", "PRON").word("up", "up", "ADP").rule("phrasal-verb", "gave", "up"));
		dailyDialogHas(dialogue("train-0", "Health", "Do you smoke?", "No, I gave it up."));
		load("dailydialog");
		analyzer.returns(sentence("The doctor gave me water up there.").word("gave", "give", "VERB")
			.word("me", "I", "PRON").word("water", "water", "NOUN").word("up", "up", "ADV"));
		tatoebaHas("", "1|The doctor gave me water up there.");
		load("tatoeba");

		mvc.perform(get("/api/library/items?phrase=give up"))
			.andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items[0].highlights[*].start").value(contains(turns.indexOf("gave"), turns.indexOf("up."))))
			.andExpect(jsonPath("$.items[0].highlights[0].end").value(turns.indexOf("gave") + 4));
		mvc.perform(get("/api/library/items?phrase=give up&topic=travel")).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(get("/api/library/items?phrase=give up&type=CONVERSATION&page=1"))
			.andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items", hasSize(0)));
		mvc.perform(get("/api/library/items")).andExpect(jsonPath("$.items[0].highlights", hasSize(0)));

		// Another form, and words that are no known phrase.
		analyzer.returns(sentence("gave up").word("gave", "give", "VERB").word("up", "up", "ADP"));
		mvc.perform(get("/api/library/items?phrase=gave up")).andExpect(jsonPath("$.totalItems").value(1));
		analyzer.returns(sentence("give water").word("give", "give", "VERB").word("water", "water", "NOUN"));
		mvc.perform(get("/api/library/items?phrase=give water"))
			.andExpect(jsonPath("$.items[*].content").value(contains("The doctor gave me water up there.")));
		analyzer.returns(sentence("smoke").word("smoke", "smoke", "VERB"));
		mvc.perform(get("/api/library/items?phrase=smoke")).andExpect(jsonPath("$.totalItems").value(1));
		analyzer.returns();
		mvc.perform(get("/api/library/items?phrase=?!")).andExpect(jsonPath("$.totalItems").value(0));
		analyzer.stop();
		mvc.perform(get("/api/library/items?phrase=give up")).andExpect(jsonPath("$.totalItems").value(1));
		mvc.perform(get("/api/library/items?phrase=give water")).andExpect(jsonPath("$.totalItems").value(1));
	}

	/** US-16 */
	@Test
	void savesAnItemIntoACollection() throws Exception {
		tatoebaHas("", "1|The train was sold.");
		load("tatoeba");
		int trains = read(send(post("/api/collections"), Map.of("name", "Trains")), "$.id");
		int itemId = read(mvc.perform(get("/api/library/items")), "$.items[0].id");
		int textId = read(mvc.perform(post("/api/library/items/{id}/save?collectionId={c}", itemId, trains)), "$.textId");
		getText(textId).andExpect(jsonPath("$.collection.name").value("Trains"));
		mvc.perform(delete("/api/collections/{id}", trains)).andExpect(status().isNoContent());
	}

	@Test
	void showsTwentyItemsPerPage() throws Exception {
		var rows = new String[45];
		for (int i = 0; i < rows.length; i++) {
			rows[i] = (i + 1) + "|We waited for train number " + i + ".";
		}
		tatoebaHas("", rows);
		load("tatoeba");
		mvc.perform(get("/api/library/items?page=2"))
			.andExpect(jsonPath("$.items", hasSize(5)))
			.andExpect(jsonPath("$.totalPages").value(3));
	}

	@Test
	void anItemIsMineOnlyAfterSavingIt() throws Exception {
		analyzer.returns(sentence("The train was sold.").word("train", "train", "NOUN").rule("passive", "was", "sold"));
		tatoebaHas("", "77|The train was sold.");
		load("tatoeba");
		mvc.perform(get("/api/texts")).andExpect(jsonPath("$.totalItems").value(0));
		mvc.perform(get("/api/search?q=train")).andExpect(jsonPath("$.sentences.totalItems").value(0));
		mvc.perform(get("/api/graph/sentences?limit=50")).andExpect(jsonPath("$.nodes", hasSize(0)));
		mvc.perform(get("/api/rules/passive/sentences")).andExpect(jsonPath("$.totalItems").value(0));

		int itemId = read(mvc.perform(get("/api/library/items")), "$.items[0].id");
		int textId = read(mvc.perform(post("/api/library/items/{id}/save", itemId)).andExpect(status().isOk()), "$.textId");
		getText(textId).andExpect(jsonPath("$.content").value("The train was sold."))
			.andExpect(jsonPath("$.source").value("Tatoeba 77, CC BY 2.0 FR"))
			.andExpect(jsonPath("$.status").value("ANALYZED"));
		mvc.perform(get("/api/search?q=train")).andExpect(jsonPath("$.sentences.totalItems").value(1));
		mvc.perform(get("/api/library/items")).andExpect(jsonPath("$.items[0].textId").value(textId));
		mvc.perform(post("/api/library/items/{id}/save", itemId)).andExpect(jsonPath("$.textId").value(textId));
		mvc.perform(get("/api/texts")).andExpect(jsonPath("$.totalItems").value(1));

		mvc.perform(delete("/api/texts/{id}", textId)).andExpect(status().isNoContent());
		mvc.perform(get("/api/library/items")).andExpect(jsonPath("$.items[0].textId").isEmpty());
		int newTextId = read(mvc.perform(post("/api/library/items/{id}/save", itemId)), "$.textId");
		assertThat(newTextId).isNotEqualTo(textId);
		mvc.perform(post("/api/library/items/0/save")).andExpect(status().isNotFound());
	}

	@Test
	void theAnalysisContinuesLaterWhenTheAnalyzerIsUnavailable() throws Exception {
		analyzer.stop();
		tatoebaHas("", "1|The train was sold.", "2|The doctor was called.");
		load("tatoeba");
		mvc.perform(get("/api/library")).andExpect(jsonPath("$.waiting").value(2));
		mvc.perform(get("/api/library/items")).andExpect(jsonPath("$.totalItems").value(2));

		analyzer.start();
		mvc.perform(post("/api/library/analyze")).andExpect(status().isAccepted());
		waitUntilIdle();
		mvc.perform(get("/api/library")).andExpect(jsonPath("$.waiting").value(0));
	}

	/** US-20 */
	@Test
	void hasGermanSentencesOfItsOwn() throws Exception {
		tatoebaHas("", "1|The train was sold.");
		load("tatoeba");
		germanTatoebaHas("""
				2\tquote
				3\tOld orthography
				4\tvulgar
				5\tby Goethe
				6\tSchach
				7\t@change
				""", "1|Der Zug hat heute Verspätung.", "2|Der Arzt ist die beste Arznei.", "3|Der Zug war gestern voll.",
				"4|Der Arzt ist ein Idiot.", "5|Der Regen fällt auf den See.", "6|Er hat zweimal gewonnen.",
				"7|Der Arzt sind nicht da.", "8|Ich glaube, daß der Zug kommt.", "9|Der Arzt sitzt im Zug und liest.",
				"10|Das hat gar kein Thema.");
		analyzer.returns(sentence("Der Zug hat heute Verspätung.").word("Zug", "Zug", "NOUN").rule("de-praesens", "hat"));
		load("tatoeba-de");

		mvc.perform(get("/api/library?language=de"))
			.andExpect(jsonPath("$.sources[*].id").value(contains("tatoeba-de")))
			.andExpect(jsonPath("$.sources[0].items").value(2))
			.andExpect(jsonPath("$.topics.length()").value(13));
		mvc.perform(get("/api/library")).andExpect(jsonPath("$.sources[*].id").value(contains("tatoeba", "dailydialog")));
		mvc.perform(get("/api/library/items?language=de&topic=sports-and-free-time"))
			.andExpect(jsonPath("$.items[*].content").value(contains("Er hat zweimal gewonnen.")));
		mvc.perform(get("/api/library/items?language=de&topic=travel&ruleId=de-praesens"))
			.andExpect(jsonPath("$.items[*].content").value(contains("Der Zug hat heute Verspätung.")));
		mvc.perform(get("/api/library/items")).andExpect(jsonPath("$.totalItems").value(1));

		int item = jdbc.queryForObject("SELECT id FROM library_item WHERE source = 'tatoeba-de' AND external_id = '1'",
				Integer.class);
		mvc.perform(post("/api/library/items/{id}/save", item)).andExpect(status().is2xxSuccessful());
		mvc.perform(get("/api/texts?language=de"))
			.andExpect(jsonPath("$.items[0].content").value("Der Zug hat heute Verspätung."));
		assertThat(analyzer.language()).isEqualTo("de");
	}

}
