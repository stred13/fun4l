package com.fun4l.langrot_backend.text;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Reads the text files that Anki exports ("Notes in Plain Text" and "Cards in Plain Text"). The lines at the top that
 * start with # say how to read the rest: https://docs.ankiweb.net/importing/text-files.html
 */
final class AnkiFile {

	private static final String HOW_TO_EXPORT = "In Anki, export “Notes in Plain Text (.txt)”";

	private static final Map<String, Character> SEPARATORS = Map.of("tab", '\t', "comma", ',', "semicolon", ';', "space", ' ',
			"pipe", '|', "colon", ':');

	/** An inner deletion, as in {{c1::went::hint}}. Deletions can be inside each other. */
	private static final Pattern CLOZE = Pattern.compile("\\{\\{c[\\d,]+::((?:(?!\\{\\{c[\\d,]+::|\\}\\}|::).)*+)(?:::(?:(?!\\{\\{c[\\d,]+::|\\}\\}).)*+)?\\}\\}",
			Pattern.DOTALL);

	private static final Pattern SOUND = Pattern.compile("\\[sound:[^\\]]*\\]");

	private final String content;

	private final Map<String, String> header = new HashMap<>();

	private int position = 0;

	private int line = 1;

	private AnkiFile(String content) {
		this.content = content;
	}

	/**
	 * @param line the line of the file where the note starts, from 1
	 * @param text the first field
	 * @param note the other fields, each on its own line
	 * @param deck the name of the deck, or an empty string if the file does not say it
	 */
	record Note(int line, String text, String note, String tags, String deck) {
	}

	static List<Note> read(byte[] bytes) {
		var file = new AnkiFile(decode(bytes).replace("\r\n", "\n").replace('\r', '\n'));
		file.readHeader();
		return file.readNotes();
	}

	private void readHeader() {
		while (position < content.length() && content.charAt(position) == '#') {
			String text = nextLine().substring(1);
			int colon = text.indexOf(':');
			if (colon >= 0) {
				// The value can be a tab, so it is not stripped here.
				header.put(text.substring(0, colon).strip().toLowerCase(Locale.ROOT), text.substring(colon + 1));
			}
		}
		if (value("html").equalsIgnoreCase("true")) {
			throw badFile("The file has HTML. " + HOW_TO_EXPORT + " without “Include HTML and media references”.");
		}
	}

	private List<Note> readNotes() {
		char separator = separator();
		int deckColumn = column("deck");
		int tagsColumn = column("tags");
		var notFields = Set.copyOf(List.of(deckColumn, tagsColumn, column("guid"), column("notetype")));
		var notes = new ArrayList<Note>();
		while (position < content.length()) {
			if (content.charAt(position) == '#') {
				nextLine();
				continue;
			}
			int start = line;
			List<String> cells = nextRow(separator);
			if (cells.stream().allMatch(String::isBlank)) {
				continue;
			}
			var fields = new ArrayList<String>();
			for (int i = 0; i < cells.size(); i++) {
				if (!notFields.contains(i)) {
					fields.add(plain(cells.get(i)));
				}
			}
			String text = fields.isEmpty() ? "" : fields.getFirst();
			String note = fields.stream().skip(1).filter(field -> !field.isBlank()).collect(Collectors.joining("\n"));
			String deck = cell(cells, deckColumn).strip();
			notes.add(new Note(start, text, note, tags(cell(cells, tagsColumn)), deck.isEmpty() ? value("deck") : deck));
		}
		return notes;
	}

	private char separator() {
		String name = header.getOrDefault("separator", "");
		if (name.length() == 1 && SEPARATORS.containsValue(name.charAt(0))) {
			return name.charAt(0);
		}
		Character separator = SEPARATORS.get(name.strip().toLowerCase(Locale.ROOT));
		if (separator != null) {
			return separator;
		}
		// Old versions of Anki write no header, but always tabs.
		if (!content.isBlank() && content.indexOf('\t', position) < 0) {
			throw badFile("This is not a text file from Anki. " + HOW_TO_EXPORT + ".");
		}
		return '\t';
	}

	/** The index of a column that is not a field, or -1. The header counts from 1. */
	private int column(String name) {
		String number = value(name + " column");
		return number.matches("[1-9]\\d{0,3}") ? Integer.parseInt(number) - 1 : -1;
	}

	private String value(String key) {
		return header.getOrDefault(key, "").strip();
	}

	/** The tags of the note, and the ones that the header gives to all notes. */
	private String tags(String cell) {
		return Stream.of(cell, value("tags"))
			.flatMap(tags -> Stream.of(tags.strip().split("\\s+")))
			.filter(tag -> !tag.isEmpty())
			.collect(Collectors.toCollection(LinkedHashSet::new))
			.stream()
			.collect(Collectors.joining(", "));
	}

	private String nextLine() {
		int end = content.indexOf('\n', position);
		String text = content.substring(position, end < 0 ? content.length() : end);
		position = end < 0 ? content.length() : end + 1;
		line++;
		return text;
	}

	/** A field in double quotes can have separators and line breaks. Other quotes are part of the field. */
	private List<String> nextRow(char separator) {
		int start = line;
		var cells = new ArrayList<String>();
		var cell = new StringBuilder();
		boolean quoted = false;
		boolean fieldStart = true;
		while (position < content.length()) {
			char c = content.charAt(position++);
			if (c == '\n') {
				line++;
			}
			if (quoted) {
				if (c != '"') {
					cell.append(c);
				}
				else if (position < content.length() && content.charAt(position) == '"') {
					cell.append(c);
					position++;
				}
				else {
					quoted = false;
				}
			}
			else if (c == '\n') {
				break;
			}
			else if (c == separator) {
				cells.add(cell.toString());
				cell.setLength(0);
				fieldStart = true;
				continue;
			}
			else if (c == '"' && fieldStart) {
				quoted = true;
			}
			else {
				cell.append(c);
			}
			fieldStart = false;
		}
		if (quoted) {
			throw badFile("Line " + start + " has an opening quote (\") without a closing quote.");
		}
		cells.add(cell.toString());
		return cells;
	}

	private static String cell(List<String> cells, int index) {
		return index >= 0 && index < cells.size() ? cells.get(index) : "";
	}

	/** The words that I see in Anki when the answer is shown. */
	private static String plain(String field) {
		String text = SOUND.matcher(field).replaceAll("");
		for (String before = null; !text.equals(before);) {
			before = text;
			text = CLOZE.matcher(text).replaceAll("$1");
		}
		return text.strip();
	}

	private static String decode(byte[] file) {
		if (file.length > 1 && file[0] == 'P' && file[1] == 'K') {
			throw badFile("This is an Anki package. " + HOW_TO_EXPORT + " instead.");
		}
		try {
			String content = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
			return content.startsWith("\uFEFF") ? content.substring(1) : content;
		}
		catch (CharacterCodingException e) {
			throw badFile("The file is not saved as UTF-8. " + HOW_TO_EXPORT + ".");
		}
	}

	private static ResponseStatusException badFile(String message) {
		return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
	}

}
