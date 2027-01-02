package com.fun4l.langrot_backend.phrase;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.fun4l.langrot_backend.text.Span;

/** Finds known phrases in a sentence, in any form and also when other words are between their words. */
final class PhraseMatcher {

	private final PhraseLanguage language;

	private final Map<String, List<Phrase>> byMainWord = new HashMap<>();

	/** @param phrases phrases of this language */
	PhraseMatcher(String language, Collection<Phrase> phrases) {
		this.language = PhraseLanguage.of(language);
		for (Phrase phrase : phrases) {
			byMainWord.computeIfAbsent(mainWord(phrase), word -> new ArrayList<>()).add(phrase);
		}
	}

	private String mainWord(Phrase phrase) {
		List<String> words = phrase.words();
		return words.get(language.mainWord(words));
	}

	Stream<Phrase> phrases() {
		return byMainWord.values().stream().flatMap(List::stream);
	}

	/** A word of a sentence, as the analyzer found it. */
	record Word(Span span, String form, String lemma, String pos, String features) {

		Word {
			form = form.toLowerCase(Locale.ROOT);
			lemma = lemma.toLowerCase(Locale.ROOT);
		}

		boolean is(String word) {
			return lemma.equals(word) || form.equals(word);
		}

		/** The analyzer sees "got" in "got married" as a helper verb. */
		boolean isVerb() {
			return pos.equals("VERB") || pos.equals("AUX") && lemma.equals("get");
		}

		boolean isNoun() {
			return pos.equals("NOUN") || pos.equals("PROPN");
		}

	}

	/** @param matches one list of spans for each place */
	record Found(Phrase phrase, List<List<Span>> matches) {
	}

	private record Match(Phrase phrase, List<Integer> places) {
	}

	/** @param particles the verbs with their particles or prepositions that the analyzer found */
	List<Found> find(String text, List<Word> words, List<List<Span>> particles) {
		PhraseSentence sentence = language.sentence(text, words, startsOf(particles));
		var matches = new ArrayList<Match>();
		for (int i = 0; i < words.size(); i++) {
			for (Phrase phrase : candidates(words.get(i))) {
				List<Integer> places = sentence.places(phrase, i);
				if (!places.isEmpty()) {
					matches.add(new Match(phrase, places));
				}
			}
		}
		var found = new LinkedHashMap<Long, Found>();
		for (Match match : matches) {
			if (matches.stream().noneMatch(other -> isLonger(other, match))) {
				found.computeIfAbsent(match.phrase().id(), id -> new Found(match.phrase(), new ArrayList<>()))
					.matches()
					.add(match.places().stream().sorted().map(i -> words.get(i).span()).toList());
			}
		}
		return List.copyOf(found.values());
	}

	/** "Get out of" is better than "get out". */
	private static boolean isLonger(Match other, Match match) {
		return other.places().size() > match.places().size() && other.places().containsAll(match.places());
	}

	private List<Phrase> candidates(Word word) {
		List<Phrase> byLemma = byMainWord.getOrDefault(word.lemma(), List.of());
		if (word.form().equals(word.lemma())) {
			return byLemma;
		}
		return Stream.concat(byLemma.stream(), byMainWord.getOrDefault(word.form(), List.of()).stream()).toList();
	}

	private static Set<List<Integer>> startsOf(List<List<Span>> particles) {
		var starts = new HashSet<List<Integer>>();
		particles.forEach(match -> starts.add(match.stream().map(Span::start).toList()));
		return starts;
	}

}
