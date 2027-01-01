package com.fun4l.langrot_backend.text;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.collection.CollectionService;

/** Saves the texts of a file. They are analyzed later, because that takes longer than a request may. */
@Service
public class TextImportService {

	private static final List<String> HEADER = List.of("text", "note", "source");

	private final TextRepository texts;

	private final JdbcClient jdbc;

	private final CollectionService collections;

	TextImportService(TextRepository texts, JdbcClient jdbc, CollectionService collections) {
		this.texts = texts;
		this.jdbc = jdbc;
		this.collections = collections;
	}

	/** What to do with a text that is already saved. */
	public enum Duplicates {

		SKIP, UPDATE, ADD

	}

	public record Result(int added, int updated, int skipped, List<Problem> problems) {
	}

	public record Problem(int row, String message) {
	}

	/** New texts go into the collection, or into the default one if it is null. Texts that I already have stay where they are. */
	@Transactional
	public Result importFile(byte[] file, Duplicates duplicates, Long collectionId) {
		long collection = collections.idOrDefault(collectionId);
		List<CsvFile.Row> rows = CsvFile.read(file);
		if (!rows.isEmpty() && isHeader(rows.getFirst())) {
			rows = rows.subList(1, rows.size());
		}
		if (rows.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file has no texts.");
		}

		// The hash of each saved text, and the texts of this file that were saved before the current row.
		Map<String, List<Text>> saved = duplicates == Duplicates.ADD ? Map.of() : findSaved(rows);
		var added = new ArrayList<Text>();
		var problems = new ArrayList<Problem>();
		int updated = 0;
		int skipped = 0;
		for (CsvFile.Row row : rows) {
			String problem = problemWith(row);
			if (problem != null) {
				problems.add(new Problem(row.number(), problem));
				continue;
			}
			String content = contentOf(row);
			String note = TextService.emptyToNull(row.cell(1).strip());
			String source = TextService.emptyToNull(row.cell(2).strip());
			List<Text> same = saved.getOrDefault(hash(content), List.of());
			if (same.isEmpty()) {
				var text = new Text(TextService.LANGUAGE, content, note, source, collection);
				added.add(text);
				if (duplicates != Duplicates.ADD) {
					saved.put(hash(content), List.of(text));
				}
			}
			else if (duplicates == Duplicates.SKIP) {
				skipped++;
			}
			else {
				same.forEach(text -> update(text, note, source));
				updated++;
			}
		}
		texts.saveAll(added);
		return new Result(added.size(), updated, skipped, problems);
	}

	/** An empty cell keeps the saved value. */
	private static void update(Text text, String note, String source) {
		if (note != null) {
			text.setNote(note);
		}
		if (source != null) {
			text.setSource(source);
		}
	}

	private static boolean isHeader(CsvFile.Row row) {
		return row.cells().size() <= HEADER.size() && row.cells()
			.stream()
			.map(cell -> cell.strip().toLowerCase())
			.toList()
			.equals(HEADER.subList(0, row.cells().size()));
	}

	private static String problemWith(CsvFile.Row row) {
		if (row.misplacedQuote()) {
			return "There is text after a closing quote. Write a quote inside a quoted text twice (\"\").";
		}
		if (row.cells().size() > CsvFile.COLUMNS) {
			return "The row has more than 3 columns. Put a note or source that contains a comma in double quotes.";
		}
		String content = contentOf(row);
		if (content.isBlank()) {
			return "The text is empty.";
		}
		if (content.length() > TextService.MAX_LENGTH) {
			return "The text has more than 10,000 characters.";
		}
		if (row.cells().stream().anyMatch(cell -> cell.indexOf('\0') >= 0)) {
			return "The row has a character that cannot be saved.";
		}
		return null;
	}

	private static String contentOf(CsvFile.Row row) {
		return TextService.joinAccents(trim(row.cell(0)));
	}

	/** Removes the same characters as btrim in the index on the hash. */
	private static String trim(String text) {
		return text.replaceAll("^[ \\t\\r\\n]+|[ \\t\\r\\n]+$", "");
	}

	private static String hash(String content) {
		return DigestUtils.md5DigestAsHex(content.getBytes(StandardCharsets.UTF_8));
	}

	private Map<String, List<Text>> findSaved(List<CsvFile.Row> rows) {
		String[] hashes = rows.stream().map(row -> hash(contentOf(row))).distinct().toArray(String[]::new);
		var hashById = new HashMap<Long, String>();
		jdbc.sql("""
				SELECT id, md5(btrim(content, E' \\t\\r\\n')) AS hash FROM text
				WHERE md5(btrim(content, E' \\t\\r\\n')) = ANY(string_to_array(:hashes, ','))
				""")
			.param("hashes", String.join(",", hashes))
			.query(row -> {
				hashById.put(row.getLong("id"), row.getString("hash"));
			});
		var saved = new HashMap<String, List<Text>>();
		for (Text text : texts.findAllById(hashById.keySet())) {
			saved.computeIfAbsent(hashById.get(text.getId()), key -> new ArrayList<>()).add(text);
		}
		return saved;
	}

}
