package com.fun4l.langrot_backend.text;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Reads CSV as spreadsheet programs write it (RFC 4180), and also sentences with commas that are not in quotes. In a
 * sentence a comma is followed by a space, and between two columns it is not.
 */
final class CsvFile {

	static final int COLUMNS = 3;

	/** Someone who writes the column names with spaces writes the rows like that too. */
	private static final Pattern SPACED_HEADER = Pattern.compile("\\s*text\\s*,[ \\t]+note\\b", Pattern.CASE_INSENSITIVE);

	/** A comma as in 1,000. */
	private static final Pattern THOUSANDS = Pattern.compile("(?<=\\d),(?=\\d{3}(?!\\d))");

	private CsvFile() {
	}

	/**
	 * @param number the row number in a spreadsheet, starting at 1
	 * @param misplacedQuote there is text after a closing quote, so the row cannot be read reliably
	 */
	record Row(int number, List<String> cells, boolean misplacedQuote) {

		String cell(int index) {
			return index < cells.size() ? cells.get(index) : "";
		}

		boolean isEmpty() {
			return cells.stream().allMatch(String::isBlank);
		}

	}

	static List<Row> read(byte[] file) {
		String content = decode(file);
		// Some languages use another separator. A sentence can contain one too, so every row must agree.
		for (char separator : new char[] { '\t', ';' }) {
			if (content.indexOf(separator) >= 0) {
				List<Row> rows = tryParse(content, separator);
				if (!rows.isEmpty() && rows.stream().allMatch(row -> row.cells().size() == COLUMNS)) {
					return rows;
				}
			}
		}
		return parse(content, ',', !SPACED_HEADER.matcher(content).lookingAt());
	}

	private static List<Row> tryParse(String content, char separator) {
		try {
			return parse(content, separator, false);
		}
		catch (ResponseStatusException e) {
			return List.of();
		}
	}

	/** @param sentences whether a row may have commas that belong to a sentence */
	private static List<Row> parse(String content, char separator, boolean sentences) {
		var rows = new ArrayList<Row>();
		var cells = new ArrayList<String>();
		var cell = new StringBuilder();
		boolean quoted = false;
		boolean closed = false;
		// Where each cell of the row starts, and which cells have text after a closing quote.
		var starts = new ArrayList<Integer>(List.of(0));
		var misplaced = new ArrayList<Boolean>();
		boolean misplacedQuote = false;
		// A quote around the text shows where it ends, so every other comma is between two columns.
		boolean textQuoted = false;
		int number = 1;
		// The added line break ends the last row.
		String text = content.replace("\r\n", "\n").replace('\r', '\n') + "\n";
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (quoted) {
				if (c != '"') {
					cell.append(c);
				}
				else if (text.charAt(i + 1) == '"') {
					cell.append(c);
					i++;
				}
				else {
					quoted = false;
					closed = true;
				}
			}
			else if (c == '\n' || c == separator
					&& (!sentences || textQuoted || closed || !belongsToSentence(text, i))) {
				cells.add(cell.toString());
				misplaced.add(misplacedQuote);
				misplacedQuote = false;
				cell.setLength(0);
				closed = false;
				if (c == '\n') {
					int extra = cells.size() - COLUMNS;
					if (sentences && !textQuoted && extra > 0) {
						// The last two commas are the ones between the columns.
						cells.subList(0, extra + 1).clear();
						misplaced.subList(0, extra + 1).clear();
						cells.addFirst(text.substring(starts.getFirst(), starts.get(extra + 1) - 1));
					}
					var row = new Row(number++, List.copyOf(cells), misplaced.contains(true));
					if (!row.isEmpty()) {
						rows.add(row);
					}
					cells.clear();
					misplaced.clear();
					starts.clear();
					textQuoted = false;
				}
				starts.add(i + 1);
			}
			else if (closed) {
				misplacedQuote |= !Character.isWhitespace(c);
			}
			else if (c == '"' && cell.toString().isBlank()) {
				cell.setLength(0);
				quoted = true;
				textQuoted |= cells.isEmpty();
			}
			else {
				cell.append(c);
			}
		}
		if (quoted) {
			throw badFile("Row " + number + " has an opening quote (\") without a closing quote.");
		}
		return rows;
	}

	private static boolean belongsToSentence(String text, int comma) {
		int next = comma + 1;
		while (text.charAt(next) == ' ' || text.charAt(next) == '\u00A0') {
			next++;
		}
		// Only spaces until the next comma or the end of the row: an empty cell.
		boolean space = next > comma + 1 && text.charAt(next) != ',' && text.charAt(next) != '\n';
		return space || THOUSANDS.matcher(text).region(comma, text.length()).useTransparentBounds(true).lookingAt();
	}

	private static String decode(byte[] file) {
		if (startsWith(file, 0xFF, 0xFE)) {
			return decode(file, 2, StandardCharsets.UTF_16LE);
		}
		if (startsWith(file, 0xFE, 0xFF)) {
			return decode(file, 2, StandardCharsets.UTF_16BE);
		}
		return decode(file, startsWith(file, 0xEF, 0xBB, 0xBF) ? 3 : 0, StandardCharsets.UTF_8);
	}

	private static String decode(byte[] file, int start, Charset charset) {
		try {
			return charset.newDecoder().decode(ByteBuffer.wrap(file, start, file.length - start)).toString();
		}
		catch (CharacterCodingException e) {
			throw badFile("The file is not saved as UTF-8. In Excel, choose the file type \"CSV UTF-8\".");
		}
	}

	private static boolean startsWith(byte[] file, int... bytes) {
		if (file.length < bytes.length) {
			return false;
		}
		for (int i = 0; i < bytes.length; i++) {
			if ((file[i] & 0xFF) != bytes[i]) {
				return false;
			}
		}
		return true;
	}

	private static ResponseStatusException badFile(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

}
