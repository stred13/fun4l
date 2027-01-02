package com.fun4l.langrot_backend.phrase;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.phrase.Phrase.Kind;
import com.fun4l.langrot_backend.phrase.Phrase.Meaning;
import com.fun4l.langrot_backend.phrase.Phrase.Source;

/** Adds the phrases of the files at startup. Phrases that are already there stay, because the learner may have edited them. */
@Component
class PhraseCatalog implements SmartInitializingSingleton {

	/** If two files of a language have the same phrase, the first one counts. */
	private static final List<File> FILES = List.of(
			new File(Language.ENGLISH, "phrasal-verbs-app", Kind.PHRASAL_VERB, Source.APP),
			new File(Language.ENGLISH, "phrasal-verbs", Kind.PHRASAL_VERB, Source.WIKTIONARY),
			new File(Language.ENGLISH, "collocations-app", Kind.COLLOCATION, Source.APP),
			new File(Language.ENGLISH, "collocations-wiktionary", Kind.COLLOCATION, Source.WIKTIONARY),
			new File(Language.GERMAN, "separable-verbs-app", Kind.SEPARABLE_VERB, Source.APP),
			new File(Language.GERMAN, "separable-verbs-wiktionary", Kind.SEPARABLE_VERB, Source.WIKTIONARY),
			new File(Language.GERMAN, "verbs-with-prepositions", Kind.VERB_PREPOSITION, Source.APP),
			new File(Language.GERMAN, "german-collocations-app", Kind.COLLOCATION, Source.APP),
			new File(Language.GERMAN, "german-collocations-wiktionary", Kind.COLLOCATION, Source.WIKTIONARY));

	private final JdbcTemplate jdbc;

	private final TransactionTemplate transaction;

	PhraseCatalog(JdbcTemplate jdbc, TransactionTemplate transaction) {
		this.jdbc = jdbc;
		this.transaction = transaction;
	}

	private record File(String language, String name, Kind kind, Source source) {
	}

	@Override
	public void afterSingletonsInstantiated() {
		transaction.executeWithoutResult(tx -> update());
	}

	void update() {
		var known = new HashSet<>(jdbc.queryForList("SELECT language || ' ' || match_key FROM phrase", String.class));
		var phrases = new ArrayList<Object[]>();
		var meanings = new ArrayList<Object[]>();
		for (File file : FILES) {
			read(file.name()).forEach((text, entries) -> {
				String language = file.language();
				String key = PhraseWords.key(language, text);
				if (!known.add(language + " " + key)) {
					return;
				}
				phrases.add(new Object[] { language, file.kind().name(), text, key, file.source().name() });
				for (int i = 0; i < entries.size(); i++) {
					meanings.add(new Object[] { i, entries.get(i).definition(), entries.get(i).example(), language, key });
				}
			});
		}
		jdbc.batchUpdate("INSERT INTO phrase (language, kind, text, match_key, source) VALUES (?, ?, ?, ?, ?)", phrases);
		jdbc.batchUpdate("""
				INSERT INTO phrase_meaning (phrase_id, position, definition, example)
				SELECT id, ?, ?, ? FROM phrase WHERE language = ? AND match_key = ?
				""", meanings);
	}

	/** Each line is "phrase | definition | example". A phrase with several meanings has several lines. */
	private static Map<String, List<Meaning>> read(String name) {
		var file = new ClassPathResource("phrases/" + name + ".txt");
		var phrases = new LinkedHashMap<String, List<Meaning>>();
		try {
			file.getContentAsString(StandardCharsets.UTF_8).lines().filter(line -> !line.startsWith("#")).forEach(line -> {
				String[] cells = line.split(" \\| ");
				if (cells.length != 3) {
					throw new IllegalStateException("This line in " + file + " needs three parts: " + line);
				}
				phrases.computeIfAbsent(cells[0], text -> new ArrayList<>()).add(new Meaning(cells[1], cells[2]));
			});
			return phrases;
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot read " + file, e);
		}
	}

}
