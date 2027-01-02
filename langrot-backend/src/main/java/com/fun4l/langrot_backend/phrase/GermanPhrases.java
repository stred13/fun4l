package com.fun4l.langrot_backend.phrase;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.util.StringUtils;

import com.fun4l.langrot_backend.phrase.PhraseMatcher.Word;

final class GermanPhrases implements PhraseLanguage {

	static final GermanPhrases INSTANCE = new GermanPhrases();

	/** Articles, and words that stand for any person or thing. "Sich" is "mich" in "ich freue mich". */
	private static final Set<String> IGNORED = Set.of("der", "die", "das", "den", "dem", "des", "ein", "eine", "einen",
			"einem", "einer", "eines", "jemand", "jemanden", "jemandem", "jemandes", "etwas", "sich");

	private static final String TO_BE = "sein";

	private static final Set<String> POSSESSIVES = Set.of(TO_BE, "seine", "seinen", "seinem", "seiner", "seines");

	private GermanPhrases() {
	}

	@Override
	public Set<String> ignoredWords() {
		return IGNORED;
	}

	@Override
	public int maxGap() {
		return GermanSentence.MAX_GAP;
	}

	/** The verb is often at the end, as in "weil ich schon lange auf den Bus warte". */
	@Override
	public boolean mustFollow(String pos) {
		return false;
	}

	/** "Einer Meinung sein" ends with the verb, and "sein Wort halten" starts with a word for any person. */
	@Override
	public List<String> keyWords(List<String> words) {
		var key = new ArrayList<>(
				words.stream().filter(word -> !IGNORED.contains(word) && !POSSESSIVES.contains(word)).toList());
		if (words.size() > 1 && words.getLast().equals(TO_BE)) {
			key.add(TO_BE);
		}
		return key;
	}

	/** The verb, which has the most different forms. */
	@Override
	public int mainWord(List<String> phrase) {
		return GermanSentence.verbOf(phrase);
	}

	/** "Auf" may also be a "darauf" in the sentence, and "in" an "im". */
	@Override
	public List<String> lookupWords(List<String> phrase) {
		return GermanSentence.withoutPrepositions(phrase);
	}

	@Override
	public PhraseSentence sentence(String text, List<Word> words, Set<List<Integer>> marks) {
		return new GermanSentence(text, words, marks);
	}

	@Override
	public boolean isVerbAfterNoun() {
		return true;
	}

	@Override
	public String written(String lemma, String pos) {
		return pos.equals("NOUN") ? StringUtils.capitalize(lemma) : lemma;
	}

}
