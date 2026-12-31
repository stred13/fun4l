package com.fun4l.langrot_backend.text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Gets the text of a PDF file. A PDF only knows lines, so this puts sentences and paragraphs together again. */
@Component
class PdfReader {

	static final int MAX_LENGTH = 500_000;

	private static final Logger log = LoggerFactory.getLogger(PdfReader.class);

	/** Marks the start of a paragraph. It cannot be typed, so it is not in a normal text. */
	private static final String PARAGRAPH = "\u0001";

	/** For example 12, - 12 - or Page 12 of 30. */
	private static final Pattern PAGE_NUMBER = Pattern.compile("(?i)[-\u2013\\s]*(page\\s+)?\\d{1,4}(\\s*(/|of)\\s*\\d{1,4})?[-\u2013\\s]*");

	/** A hyphen at the end of a line splits a word. In "Anglo-" and "10-" it belongs to the word. */
	private static final Pattern SPLIT_WORD = Pattern.compile("(?<=\\p{Ll}{2})[-\u2010\u00AD]\\n(?=\\p{Ll})");

	private static final Pattern FINISHED = Pattern.compile("(?s).*[.?!:][\"')\u201D\u2019]*");

	/** @param text the paragraphs, with an empty line between them */
	record PdfText(String text, int pages) {
	}

	PdfText read(byte[] file) {
		String start = new String(file, 0, Math.min(file.length, 1024), StandardCharsets.ISO_8859_1);
		if (!start.contains("%PDF-")) {
			throw refuse("This is not a PDF file.");
		}
		try (PDDocument document = Loader.loadPDF(file)) {
			int pages = document.getNumberOfPages();
			String text = textOf(document);
			if (text.isEmpty()) {
				throw refuse("The PDF has no text. It may be a scan, which has only pictures of the pages.");
			}
			if (text.length() > MAX_LENGTH) {
				throw refuse("The PDF has more than 500,000 characters. Split it into smaller files first.");
			}
			return new PdfText(text, pages);
		}
		catch (InvalidPasswordException e) {
			throw refuse("The PDF has a password. Save a copy without a password first.");
		}
		catch (IOException e) {
			log.warn("A PDF could not be read", e);
			throw refuse("The PDF is damaged and cannot be read.");
		}
	}

	private static String textOf(PDDocument document) throws IOException {
		var stripper = new PDFTextStripper();
		stripper.setLineSeparator("\n");
		stripper.setParagraphStart(PARAGRAPH);
		var paragraphs = new ArrayList<String>();
		long length = 0;
		for (int page = 1; page <= document.getNumberOfPages() && length <= MAX_LENGTH; page++) {
			stripper.setStartPage(page);
			stripper.setEndPage(page);
			for (String paragraph : paragraphsOf(stripper.getText(document))) {
				length += paragraph.length();
				add(paragraphs, paragraph);
			}
		}
		return paragraphs.stream().map(PdfReader::joinLines).collect(Collectors.joining("\n\n"));
	}

	private static List<String> paragraphsOf(String page) {
		var paragraphs = new ArrayList<>(Arrays.stream(page.split(PARAGRAPH))
			.map(PdfReader::clean)
			.filter(paragraph -> !paragraph.isEmpty())
			.toList());
		if (!paragraphs.isEmpty()) {
			paragraphs.set(0, withoutNumber(paragraphs.getFirst(), true));
			paragraphs.set(paragraphs.size() - 1, withoutNumber(paragraphs.getLast(), false));
		}
		return paragraphs.stream().filter(paragraph -> !paragraph.isEmpty()).toList();
	}

	/** Removes control characters, which cannot be saved, and empty lines. */
	private static String clean(String paragraph) {
		return paragraph.replaceAll("[\\p{Cntrl}&&[^\n\t]]", "")
			.lines()
			.map(line -> line.replaceAll("[\\s\u00A0]+", " ").strip())
			.filter(line -> !line.isEmpty())
			.collect(Collectors.joining("\n"));
	}

	/** Removes the page number from the first or last line of a page. */
	private static String withoutNumber(String paragraph, boolean first) {
		var lines = new ArrayList<>(paragraph.lines().toList());
		int index = first ? 0 : lines.size() - 1;
		if (!lines.isEmpty() && PAGE_NUMBER.matcher(lines.get(index)).matches()) {
			lines.remove(index);
		}
		return String.join("\n", lines);
	}

	/** A sentence may go on at the top of the next page. */
	private static void add(List<String> paragraphs, String next) {
		if (!paragraphs.isEmpty() && Character.isLowerCase(next.codePointAt(0))
				&& !FINISHED.matcher(paragraphs.getLast()).matches()) {
			paragraphs.set(paragraphs.size() - 1, paragraphs.getLast() + "\n" + next);
		}
		else {
			paragraphs.add(next);
		}
	}

	private static String joinLines(String paragraph) {
		return SPLIT_WORD.matcher(paragraph).replaceAll("").replace("\n", " ");
	}

	private static ResponseStatusException refuse(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

}
