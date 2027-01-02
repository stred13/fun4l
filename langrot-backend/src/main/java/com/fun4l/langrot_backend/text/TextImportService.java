package com.fun4l.langrot_backend.text;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.collection.CollectionService;

/** Saves the notes of an Anki file as texts. They are analyzed later, because that takes longer than a request may. */
@Service
public class TextImportService {

	private static final int MAX_DECK_NAME = 100;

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

	public record Result(int added, int updated, int skipped, List<Target> collections, List<Problem> problems) {
	}

	/** A collection that got new texts. */
	public record Target(long id, String name, int added) {
	}

	/** @param line the line of the file where the note starts */
	public record Problem(int line, String message) {
	}

	/**
	 * New texts go into the collection with the name of their deck, which is created if I do not have it. Without a deck
	 * they go into the given collection, or into the default one if it is null. Texts that I already have in this language
	 * stay where they are.
	 *
	 * @param language null for the language of the collection
	 */
	@Transactional
	public Result importFile(byte[] file, Duplicates duplicates, Long collectionId, String language) {
		var collection = collections.target(collectionId, language);
		List<AnkiFile.Note> notes = AnkiFile.read(file);
		if (notes.isEmpty()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file has no notes.");
		}

		// The hash of each saved text, and the texts of this file that were saved before the current note.
		Map<String, List<Text>> saved = duplicates == Duplicates.ADD ? Map.of() : findSaved(notes, collection.language());
		var added = new ArrayList<Text>();
		var collectionOfDeck = new HashMap<String, Long>();
		var problems = new ArrayList<Problem>();
		int updated = 0;
		int skipped = 0;
		for (AnkiFile.Note row : notes) {
			String problem = problemWith(row);
			if (problem != null) {
				problems.add(new Problem(row.line(), problem));
				continue;
			}
			String content = contentOf(row);
			String note = TextService.emptyToNull(row.note());
			String source = TextService.emptyToNull(row.tags());
			List<Text> same = saved.getOrDefault(hash(content), List.of());
			if (same.isEmpty()) {
				long target = row.deck().isEmpty() ? collection.id()
						: collectionOfDeck.computeIfAbsent(TextService.joinAccents(row.deck()),
								name -> collections.findOrAdd(name, collection.language()));
				var text = new Text(collection.language(), content, note, source, target);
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
		return new Result(added.size(), updated, skipped, targets(added), problems);
	}

	private List<Target> targets(List<Text> added) {
		var counts = new LinkedHashMap<Long, Integer>();
		added.forEach(text -> counts.merge(text.getCollectionId(), 1, Integer::sum));
		return counts.entrySet()
			.stream()
			.map(entry -> new Target(entry.getKey(), collections.get(entry.getKey()).name(), entry.getValue()))
			.toList();
	}

	/** An empty note or source keeps the saved value. */
	private static void update(Text text, String note, String source) {
		if (note != null) {
			text.setNote(note);
		}
		if (source != null) {
			text.setSource(source);
		}
	}

	private static String problemWith(AnkiFile.Note row) {
		String content = contentOf(row);
		if (content.isBlank()) {
			return "The first field is empty.";
		}
		if (content.length() > TextService.MAX_LENGTH) {
			return "The first field has more than 10,000 characters.";
		}
		if (row.deck().length() > MAX_DECK_NAME) {
			return "The name of the deck has more than 100 characters.";
		}
		if ((row.text() + row.note() + row.tags() + row.deck()).indexOf('\0') >= 0) {
			return "The note has a character that cannot be saved.";
		}
		return null;
	}

	private static String contentOf(AnkiFile.Note row) {
		return TextService.joinAccents(trim(row.text()));
	}

	/** Removes the same characters as btrim in the index on the hash. */
	private static String trim(String text) {
		return text.replaceAll("^[ \\t\\r\\n]+|[ \\t\\r\\n]+$", "");
	}

	private static String hash(String content) {
		return DigestUtils.md5DigestAsHex(content.getBytes(StandardCharsets.UTF_8));
	}

	private Map<String, List<Text>> findSaved(List<AnkiFile.Note> notes, String language) {
		String[] hashes = notes.stream().map(row -> hash(contentOf(row))).distinct().toArray(String[]::new);
		var hashById = new HashMap<Long, String>();
		jdbc.sql("""
				SELECT id, md5(btrim(content, E' \\t\\r\\n')) AS hash FROM text
				WHERE md5(btrim(content, E' \\t\\r\\n')) = ANY(string_to_array(:hashes, ','))
				  AND language = :language
				""")
			.param("hashes", String.join(",", hashes))
			.param("language", language)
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
