package com.fun4l.langrot_backend.phrase;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fun4l.langrot_backend.phrase.PhraseMatcher.Word;

/**
 * Finds phrases in an English sentence, where the words nearly always have a fixed order.
 *
 * @param particles where the verb and the particle start that the analyzer found together
 */
record EnglishSentence(String text, List<Word> words, Set<List<Integer>> particles) implements PhraseSentence {

	/** How many other words may stand between two words of a phrase, as in "make a very important decision". */
	private static final int MAX_GAP = 4;

	/** These are never an adverb, so the analyzer does not mark them as part of a phrasal verb. */
	private static final Set<String> PREPOSITIONS = Set.of("about", "across", "after", "against", "at", "for", "from",
			"into", "of", "to", "upon", "with", "without");

	/** With other verbs, an unmarked "in" nearly always starts a place or time: "stay in London". */
	private static final Set<String> VERBS_WITH_IN = Set.of("believe", "confide", "engage", "major", "participate",
			"result", "specialize", "succeed");

	private static final Set<String> AMOUNTS = Set.of("lot", "lots", "plenty", "deal", "bit");

	@Override
	public List<Integer> places(Phrase phrase, int first) {
		return phrase.kind() == Phrase.Kind.PHRASAL_VERB ? phrasalVerb(phrase.words(), first)
				: collocation(phrase.words(), first);
	}

	/** The particles must follow the verb directly, unless the analyzer saw that they belong together. */
	private List<Integer> phrasalVerb(List<String> phrase, int verb) {
		if (!words.get(verb).isVerb()) {
			return List.of();
		}
		List<String> rest = phrase.subList(1, phrase.size());
		for (int i = verb + 1; i <= verb + 1 + MAX_GAP && i + rest.size() <= words.size(); i++) {
			if (hasBreak(verb, i)) {
				return List.of();
			}
			boolean marked = particles.contains(List.of(words.get(verb).span().start(), words.get(i).span().start()));
			if (hasAll(rest, i) && (marked || i == verb + 1 && belongsToVerb(phrase, verb, i))) {
				var places = new ArrayList<>(List.of(verb));
				for (int k = 0; k < rest.size(); k++) {
					places.add(i + k);
				}
				return places;
			}
		}
		return List.of();
	}

	private boolean hasAll(List<String> rest, int start) {
		for (int k = 0; k < rest.size(); k++) {
			if (!words.get(start + k).is(rest.get(k)) || k > 0 && hasBreak(start + k - 1, start + k)) {
				return false;
			}
		}
		return true;
	}

	private boolean belongsToVerb(List<String> phrase, int verb, int first) {
		int last = first + phrase.size() - 2;
		// "I am calling to say goodbye": here "to" belongs to the next verb.
		if (phrase.getLast().equals("to") && last + 1 < words.size()
				&& words.get(last + 1).features().contains("VerbForm=Inf")) {
			return false;
		}
		if (phrase.size() > 2 || PREPOSITIONS.contains(phrase.get(1))) {
			return true;
		}
		return !phrase.get(1).equals("in") || VERBS_WITH_IN.contains(words.get(verb).lemma());
	}

	private List<Integer> collocation(List<String> phrase, int first) {
		Word head = words.get(first);
		if (phrase.size() > 1 && head.pos().equals("AUX") && !head.isVerb()) {
			return List.of();
		}
		var places = new ArrayList<>(List.of(first));
		for (String word : phrase.subList(1, phrase.size())) {
			int next = head.isVerb() ? nextPlace(places.getLast(), word) : neighbour(places.getLast(), word);
			if (next < 0) {
				return phrase.size() == 2 ? turnedAround(phrase.get(1), first) : List.of();
			}
			places.add(next);
		}
		return places;
	}

	/** Without a verb, as in "heavy rain", only another adjective may stand in between. */
	private int neighbour(int previous, String word) {
		int next = previous + 1;
		if (next + 1 < words.size() && !words.get(next).is(word) && words.get(next).pos().equals("ADJ")) {
			next++;
		}
		return next < words.size() && words.get(next).is(word) && !hasBreak(previous, next) ? next : -1;
	}

	private int nextPlace(int previous, String word) {
		for (int i = previous + 1; i <= previous + 1 + MAX_GAP && i < words.size(); i++) {
			if (hasBreak(previous, i)) {
				return -1;
			}
			Word current = words.get(i);
			if (current.is(word)) {
				return startsNewVerb(i) ? -1 : i;
			}
			if (isAmount(i)) {
				i++;
				continue;
			}
			// In "take the bus every time", the verb belongs to the bus. But "put the plan into practice" is right,
			// and so is "make a chocolate cake".
			boolean compound = i + 1 < words.size() && words.get(i + 1).is(word);
			if (current.isVerb() || current.pos().equals("NOUN") && !compound && !isLinkLater(i, previous, word)
					|| current.pos().equals("ADP")) {
				return -1;
			}
		}
		return -1;
	}

	/** "I have to go" is not "have a go", and "make sure you don't" is not "make do". */
	private boolean startsNewVerb(int i) {
		return words.get(i).pos().equals("AUX") || words.get(i).isVerb() && words.get(i - 1).is("to");
	}

	/** "A lot of" says only how much, so the noun after it still belongs to the verb. */
	private boolean isAmount(int i) {
		return i + 1 < words.size() && AMOUNTS.contains(words.get(i).lemma()) && words.get(i + 1).is("of");
	}

	/** Whether the word comes soon and is not a noun, so that it does not compete with the noun here. */
	private boolean isLinkLater(int noun, int previous, String word) {
		for (int i = noun + 1; i <= previous + 1 + MAX_GAP && i < words.size(); i++) {
			if (words.get(i).is(word)) {
				return !words.get(i).isNoun();
			}
		}
		return false;
	}

	/** "The decision was made", "the mistake that he had made". */
	private List<Integer> turnedAround(String noun, int verb) {
		if (!words.get(verb).isVerb() || !words.get(verb).features().contains("VerbForm=Part")
				|| !words.get(verb).features().contains("Tense=Past")) {
			return List.of();
		}
		for (int i = verb - 1; i >= 0 && i >= verb - 1 - MAX_GAP && !hasBreak(i, verb); i--) {
			Word current = words.get(i);
			if (current.isNoun() || current.isVerb() || current.pos().equals("ADP")) {
				return current.isNoun() && current.is(noun) ? List.of(verb, i) : List.of();
			}
		}
		return List.of();
	}

}
