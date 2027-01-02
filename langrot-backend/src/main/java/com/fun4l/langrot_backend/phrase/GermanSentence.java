package com.fun4l.langrot_backend.phrase;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.fun4l.langrot_backend.phrase.PhraseMatcher.Word;

/**
 * Finds phrases in a German sentence. The verb stands before the other words of a phrase or after them: "sie trifft eine
 * Entscheidung", "sie hat eine Entscheidung getroffen".
 *
 * @param marks where the words start that the analyzer found together: a verb with its particle, its preposition or both
 */
record GermanSentence(String text, List<Word> words, Set<List<Integer>> marks) implements PhraseSentence {

	/** How many other words may stand between the verb and the rest, because objects and times go there. */
	private static final int MAX_GAP = 8;

	/** How many may stand between the rest: "zur freien Verfügung", "in der Tat". */
	private static final int MAX_INNER_GAP = 3;

	private static final Set<String> PREPOSITIONS = Set.of("an", "auf", "aus", "bei", "durch", "für", "gegen", "in", "mit",
			"nach", "ohne", "über", "um", "unter", "von", "vor", "zu", "zwischen");

	/** "Im", "zum" and the like contain an article. */
	private static final Set<String> JOINED_ARTICLES = Set.of("am", "ans", "aufs", "beim", "durchs", "fürs", "im", "ins",
			"ums", "vom", "vors", "zum", "zur");

	/** They start a new part of the sentence, which can have its own verb. */
	private static final Set<String> CONJUNCTIONS = Set.of("und", "oder", "aber", "denn", "sondern");

	private static final Set<String> SUBJECTS = Set.of("ich", "du", "er", "wir", "ihr", "man");

	/** Helper verbs that also have a meaning of their own: "Angst haben". */
	private static final Set<String> HELPERS = Set.of("haben", "sein", "werden");

	/** The verb is the last word of a phrase, except in "warten auf" and "Angst haben vor". */
	static int verbOf(List<String> phrase) {
		int last = phrase.size() - 1;
		while (last > 0 && PREPOSITIONS.contains(phrase.get(last))) {
			last--;
		}
		return last;
	}

	static List<String> withoutPrepositions(List<String> phrase) {
		List<String> others = phrase.stream().filter(word -> !PREPOSITIONS.contains(word)).toList();
		return others.isEmpty() ? phrase : others;
	}

	@Override
	public List<Integer> places(Phrase phrase, int i) {
		List<String> all = phrase.words();
		int verb = verbOf(all);
		List<String> rest = Stream.concat(all.subList(0, verb).stream(), all.subList(verb + 1, all.size()).stream()).toList();
		if (!isVerb(i)) {
			return phrase.kind() == Phrase.Kind.COLLOCATION ? together(all.subList(0, verb), all.subList(verb + 1, all.size()), i)
					: List.of();
		}
		if (isParticle(i)) {
			return List.of();
		}
		if (rest.isEmpty()) {
			return withParticle(i);
		}
		if (phrase.kind() == Phrase.Kind.VERB_PREPOSITION && rest.size() == 1) {
			List<Integer> marked = marked(i, rest.getFirst());
			// The analyzer knows the verbs of the app, and that "auf dem Bahnhof warten" is a place.
			if (!marked.isEmpty() || phrase.source() != Phrase.Source.MINE) {
				return marked;
			}
		}
		return collocation(rest, i);
	}

	private boolean isVerb(int i) {
		return words.get(i).pos().equals("VERB") || words.get(i).pos().equals("AUX");
	}

	private boolean isFinite(int i) {
		return words.get(i).features().contains("VerbForm=Fin") || words.get(i).features().contains("Mood=Imp");
	}

	/** The "auf" of "stehe ... auf", which has the base form of the whole verb. */
	private boolean isParticle(int i) {
		Word word = words.get(i);
		return word.lemma().length() > word.form().length() + 1 && word.lemma().startsWith(word.form())
				&& IntStream.range(0, i).anyMatch(k -> isVerb(k) && words.get(k).lemma().equals(word.lemma()));
	}

	private List<Integer> withParticle(int verb) {
		for (int i = verb + 1; i < words.size() && isFinite(verb); i++) {
			if (isVerb(i) && words.get(i).lemma().equals(words.get(verb).lemma())) {
				return isParticle(i) ? List.of(verb, i) : List.of(verb);
			}
		}
		return List.of(verb);
	}

	/** "Warten" and "auf", also as "darauf" or "worauf". */
	private List<Integer> marked(int verb, String preposition) {
		int start = words.get(verb).span().start();
		return marks.stream()
			.filter(mark -> mark.contains(start))
			.map(this::numbers)
			.filter(mark -> mark.stream()
				.map(words::get)
				.anyMatch(word -> !word.lemma().equals(words.get(verb).lemma()) && isPreposition(word, preposition)))
			.findFirst()
			.orElse(List.of());
	}

	private List<Integer> numbers(List<Integer> starts) {
		return IntStream.range(0, words.size()).filter(i -> starts.contains(words.get(i).span().start())).boxed().toList();
	}

	private static boolean isPreposition(Word word, String preposition) {
		return word.is(preposition) || Set.of("da", "dar", "wo", "wor").stream().anyMatch(da -> word.is(da + preposition))
				|| JOINED_ARTICLES.contains(word.form()) && (word.form().startsWith(preposition)
						|| word.form().startsWith("am") && preposition.equals("an")
						|| word.form().startsWith("im") && preposition.equals("in")
						|| word.form().startsWith("vom") && preposition.equals("von"));
	}

	/** Phrases without a verb: "auf jeden Fall", "von Anfang an". One word is given, the others stand around it. */
	private List<Integer> together(List<String> before, List<String> after, int middle) {
		var places = new ArrayList<>(List.of(middle));
		for (int k = before.size() - 1, i = middle - 1; k >= 0; k--, i--) {
			if (i > 0 && !is(i, before.get(k)) && words.get(i).pos().equals("ADJ")) {
				i--;
			}
			if (i < 0 || !is(i, before.get(k)) || hasBreak(i, places.getFirst())) {
				return List.of();
			}
			places.addFirst(i);
		}
		for (String word : after) {
			int i = places.getLast() + 1;
			if (i >= words.size() || !is(i, word) || hasBreak(i - 1, i)) {
				return List.of();
			}
			places.add(i);
		}
		return places;
	}

	private boolean is(int i, String word) {
		return words.get(i).is(word) || PREPOSITIONS.contains(word) && isPreposition(words.get(i), word);
	}

	private List<Integer> collocation(List<String> rest, int verb) {
		List<Integer> places = withParticle(verb);
		if (isOnlyHelper(verb, rest)) {
			return List.of();
		}
		for (int distance = 1; distance <= MAX_GAP + 1; distance++) {
			for (int start : new int[] { verb - distance, verb + distance }) {
				List<Integer> others = start < 0 || start >= words.size() ? List.of() : sequence(rest, start, verb);
				if (!others.isEmpty() && (start < verb ? fitsBefore(others, verb) : fitsAfter(others, verb))) {
					return Stream.concat(places.stream(), others.stream()).distinct().sorted().toList();
				}
			}
		}
		return List.of();
	}

	/** "Hat" in "er hat Angst bekommen" is not the verb of "Angst haben". */
	private boolean isOnlyHelper(int verb, List<String> rest) {
		if (!HELPERS.contains(words.get(verb).lemma())) {
			return false;
		}
		for (int i = verb + 1; i < words.size() && !hasBreak(verb, i) && !CONJUNCTIONS.contains(words.get(i).form()); i++) {
			if (rest.stream().anyMatch(words.get(i)::is)) {
				continue; // "ich bin erkältet"
			}
			if (words.get(i).features().contains("VerbForm=Part") || words.get(i).pos().equals("VERB") && !isFinite(i)
					&& !is(i - 1, "zu")) {
				return true;
			}
		}
		// "Weil er Angst bekommen hat"
		return verb > 0 && !hasBreak(verb - 1, verb) && rest.stream().noneMatch(words.get(verb - 1)::is) && words.get(verb - 1).features().contains("VerbForm=Part")
				&& isVerb(verb - 1);
	}

	/** The words in their order from here on, with only a few others in between. */
	private List<Integer> sequence(List<String> rest, int start, int verb) {
		if (!is(start, rest.getFirst())) {
			return List.of();
		}
		var places = new ArrayList<>(List.of(start));
		for (String word : rest.subList(1, rest.size())) {
			int next = places.getLast() + 1;
			int end = Math.min(words.size() - 1, next + MAX_INNER_GAP);
			while (next <= end && !is(next, word)) {
				next++;
			}
			if (next > end || next == verb || start < verb && next > verb || hasBreak(places.getLast(), next)) {
				return List.of();
			}
			places.add(next);
		}
		return places;
	}

	/** "Eine Entscheidung treffen", "die Entscheidung wurde getroffen". */
	private boolean fitsBefore(List<Integer> others, int verb) {
		int last = others.getLast();
		if (hasBreak(last, verb)) {
			return false;
		}
		for (int i = last + 1; i < verb; i++) {
			if (words.get(i).pos().equals("VERB") || isVerb(i) && isFinite(i) && isFinite(verb)) {
				return false;
			}
		}
		// In "Die Pause macht Spaß", the break is the subject, but not in "Dieses Risiko gehe ich nicht ein".
		boolean hasOtherSubject = verb + 1 < words.size() && SUBJECTS.contains(words.get(verb + 1).form());
		return hasOtherSubject || !(isFinite(verb) && last + 1 == verb && startsPart(others.getFirst())
				&& words.get(last).features().contains("Case=Nom"));
	}

	private boolean startsPart(int i) {
		int first = i;
		while (first > 0 && !hasBreak(first - 1, first) && Set.of("DET", "ADJ", "NUM").contains(words.get(first - 1).pos())) {
			first--;
		}
		return first == 0 || hasBreak(first - 1, first) || CONJUNCTIONS.contains(words.get(first - 1).form());
	}

	/** "Sie trifft morgen eine Entscheidung". */
	private boolean fitsAfter(List<Integer> others, int verb) {
		int first = others.getFirst();
		if (!isFinite(verb) || hasBreak(verb, first)) {
			return false;
		}
		return IntStream.range(verb + 1, first).noneMatch(i -> isVerb(i) || CONJUNCTIONS.contains(words.get(i).form()));
	}

}
