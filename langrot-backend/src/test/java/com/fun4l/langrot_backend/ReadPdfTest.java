package com.fun4l.langrot_backend;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-13 */
class ReadPdfTest extends IntegrationTest {

	/** Each page is a list of lines. An empty line leaves a larger space, as between two paragraphs. */
	private static byte[] pdf(String password, String... pages) throws IOException {
		try (var document = new PDDocument(); var out = new ByteArrayOutputStream()) {
			for (String text : pages) {
				var page = new PDPage();
				document.addPage(page);
				try (var content = new PDPageContentStream(document, page)) {
					content.beginText();
					content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
					content.setLeading(14);
					content.newLineAtOffset(72, 720);
					for (String line : text.split("\n", -1)) {
						if (line.isEmpty()) {
							content.newLineAtOffset(0, -30);
						}
						else {
							content.showText(line);
							content.newLine();
						}
					}
					content.endText();
				}
			}
			if (password != null) {
				document.protect(new StandardProtectionPolicy(password, password, new AccessPermission()));
			}
			document.save(out);
			return out.toByteArray();
		}
	}

	private ResultActions upload(byte[] file) throws Exception {
		return mvc.perform(multipart("/api/texts/read-pdf")
			.file(new MockMultipartFile("file", "story.pdf", "application/pdf", file)));
	}

	private long savedTexts() {
		return jdbc.queryForObject("SELECT count(*) FROM text", Long.class);
	}

	@AfterEach
	void waitForAnalysis() throws Exception {
		Instant end = Instant.now().plus(Duration.ofSeconds(20));
		while (Boolean.TRUE.equals(read(mvc.perform(get("/api/texts/pending")), "$.running"))) {
			assertThat(Instant.now()).as("the analysis is still running").isBefore(end);
			Thread.sleep(20);
		}
	}

	@Test
	void joinsLinesSplitWordsAndPagesAndSavesNothing() throws Exception {
		upload(pdf(null, """
				The weather was so nice that we de-
				cided to walk home. It was a well-known
				path.

				Then it started to rain and we

				1""", """
				ran back to the house.

				The end.

				Page 2 of 2""")).andExpect(status().isOk())
			.andExpect(jsonPath("$.pages").value(2))
			.andExpect(jsonPath("$.text").value("""
					The weather was so nice that we decided to walk home. It was a well-known path.

					Then it started to rain and we ran back to the house.

					The end."""));
		assertThat(savedTexts()).isZero();
	}

	@Test
	void explainsWhyAFileCannotBeRead() throws Exception {
		byte[] good = pdf(null, "It rains.");
		refused("Just a text".getBytes(), "not a PDF");
		refused(new byte[0], "not a PDF");
		refused("%PDF-1.7 and then nothing".getBytes(), "damaged");
		refused(pdf("secret", "It rains."), "password");
		refused(pdf(null, ""), "no text");
		upload(good).andExpect(jsonPath("$.text").value("It rains."));
	}

	private void refused(byte[] file, String reason) throws Exception {
		upload(file).andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(containsString(reason)));
	}

	@Test
	void savesALongTextInPartsThatEndWithASentence() throws Exception {
		String paragraph = "It rains again today. ".repeat(100).strip();
		String content = (paragraph + "\n\n").repeat(10) + "It rains again today. ".repeat(800);
		int parts = read(send(post("/api/texts/parts"), Map.of("content", content, "note", "n", "source", "story.pdf"))
			.andExpect(status().isCreated()), "$.parts");
		waitForAnalysis();

		var saved = jdbc.queryForList("SELECT content, note, source, status FROM text ORDER BY id DESC");
		assertThat(saved).hasSize(parts).hasSizeBetween(4, 6);
		assertThat(saved).allSatisfy(text -> {
			assertThat((String) text.get("content")).hasSizeLessThanOrEqualTo(10_000).startsWith("It").endsWith("today.");
			assertThat(text).containsEntry("note", "n").containsEntry("status", "ANALYZED");
		});
		assertThat(saved.getFirst()).containsEntry("source", "story.pdf, part 1 of " + parts);
		assertThat(String.join(" ", saved.stream().map(text -> (String) text.get("content")).toList()).split("\\s+"))
			.containsExactly(content.split("\\s+"));
	}

	@Test
	void splitsATextWithoutSpacesButNotAnEmoji() throws Exception {
		String content = "a" + "\uD83D\uDE00".repeat(7000);
		send(post("/api/texts/parts"), Map.of("content", content)).andExpect(jsonPath("$.parts").value(2));
		List<String> saved = jdbc.queryForList("SELECT content FROM text ORDER BY id DESC", String.class);
		assertThat(String.join("", saved)).isEqualTo(content);
	}

	@Test
	void refusesBlankAndTooLongTexts() throws Exception {
		send(post("/api/texts/parts"), Map.of("content", " ")).andExpect(status().isBadRequest());
		send(post("/api/texts/parts"), Map.of("content", "a".repeat(500_001))).andExpect(status().isBadRequest());
		assertThat(savedTexts()).isZero();
	}

}
