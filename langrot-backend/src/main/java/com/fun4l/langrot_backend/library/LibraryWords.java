package com.fun4l.langrot_backend.library;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import com.fun4l.langrot_backend.analyzer.Analysis;
import com.fun4l.langrot_backend.phrase.Phrase;
import com.fun4l.langrot_backend.phrase.PhraseFinder;
import com.fun4l.langrot_backend.text.Span;

/** Keeps the words of the library items, and finds phrases in them. */
@Component
class LibraryWords {

	private static final TypeReference<List<StoredSentence>> SENTENCES = new TypeReference<>() {
	};

	private final JdbcClient jdbc;

	private final JsonMapper json;

	private final PhraseFinder phrases;

	LibraryWords(JdbcClient jdbc, JsonMapper json, PhraseFinder phrases) {
		this.jdbc = jdbc;
		this.json = json;
		this.phrases = phrases;
	}

	/**
	 * @param start where the sentence starts in the item
	 * @param particles the matches of the rule for phrasal verbs
	 */
	private record StoredSentence(int start, String text, List<Analysis.Word> words, List<List<Span>> particles) {
	}

	void save(long itemId, String content, Analysis analysis) {
		var sentences = new ArrayList<StoredSentence>();
		int end = 0;
		for (Analysis.Sentence sentence : analysis.sentences()) {
			int start = content.indexOf(sentence.text(), end);
			if (start >= 0) {
				sentences.add(new StoredSentence(start, sentence.text(), sentence.words(), PhraseFinder.particlesOf(sentence)));
				end = start + sentence.text().length();
			}
		}
		String[] terms = sentences.stream()
			.flatMap(sentence -> sentence.words().stream())
			.flatMap(word -> Stream.of(word.form(), word.lemma()))
			.map(word -> word.toLowerCase(Locale.ROOT))
			.distinct()
			.toArray(String[]::new);
		jdbc.sql("""
				INSERT INTO library_item_words (item_id, terms, sentences) VALUES (:id, :terms, :sentences::json)
				ON CONFLICT (item_id) DO UPDATE SET terms = excluded.terms, sentences = excluded.sentences
				""")
			.param("id", itemId)
			.param("terms", terms)
			.param("sentences", json.writeValueAsString(sentences))
			.update();
	}

	/** The places of the phrase in the item. Empty if it does not have the phrase. */
	List<Span> places(Phrase phrase, String storedSentences) {
		return json.readValue(storedSentences, SENTENCES)
			.stream()
			.flatMap(sentence -> phrases.places(phrase, sentence.text(), sentence.words(), sentence.particles())
				.stream()
				.map(span -> new Span(sentence.start() + span.start(), sentence.start() + span.end())))
			.toList();
	}

}
