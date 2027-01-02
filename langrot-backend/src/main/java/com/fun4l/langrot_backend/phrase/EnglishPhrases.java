package com.fun4l.langrot_backend.phrase;

import java.util.List;
import java.util.Set;

import com.fun4l.langrot_backend.phrase.PhraseMatcher.Word;

final class EnglishPhrases implements PhraseLanguage {

	static final EnglishPhrases INSTANCE = new EnglishPhrases();

	private static final Set<String> ARTICLES = Set.of("a", "an", "the");

	private static final Set<String> ANYONE = Set.of("someone", "someone's", "somebody", "somebody's", "something", "one",
			"one's", "oneself", "my", "your", "his", "her", "its", "our", "their", "'s", "'");

	private EnglishPhrases() {
	}

	@Override
	public Set<String> ignoredWords() {
		return ARTICLES;
	}

	@Override
	public int maxGap() {
		return EnglishSentence.MAX_GAP;
	}

	@Override
	public boolean mustFollow(String pos) {
		return pos.equals("ADP") || pos.equals("PART");
	}

	@Override
	public List<String> keyWords(List<String> words) {
		return words.stream().filter(word -> !ARTICLES.contains(word) && !ANYONE.contains(word)).toList();
	}

	@Override
	public int mainWord(List<String> phrase) {
		return 0;
	}

	@Override
	public List<String> lookupWords(List<String> phrase) {
		return phrase;
	}

	@Override
	public PhraseSentence sentence(String text, List<Word> words, Set<List<Integer>> marks) {
		return new EnglishSentence(text, words, marks);
	}

	@Override
	public boolean isVerbAfterNoun() {
		return false;
	}

	@Override
	public String written(String lemma, String pos) {
		return lemma;
	}

}
