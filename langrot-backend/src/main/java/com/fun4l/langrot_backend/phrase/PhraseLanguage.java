package com.fun4l.langrot_backend.phrase;

import java.util.List;
import java.util.Set;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.phrase.PhraseMatcher.Word;

/** Everything about phrases that is different in each language. */
public interface PhraseLanguage {

	static PhraseLanguage of(String language) {
		return switch (language) {
			case Language.ENGLISH -> EnglishPhrases.INSTANCE;
			case Language.GERMAN -> GermanPhrases.INSTANCE;
			default -> throw new IllegalArgumentException("There are no phrases for the language " + language);
		};
	}

	/** Words that do not count when the learner searches for a phrase, such as articles. */
	Set<String> ignoredWords();

	/** How many other words may stand between two words of a phrase. */
	int maxGap();

	/** True for a word class that only belongs to a phrase when it follows the word before it, as in "give it up". */
	boolean mustFollow(String pos);

	/**
	 * The words of a phrase that a sentence must have. Besides the ignored words, this leaves out words that stand for any
	 * person or thing: "do one's best" is also "did my best".
	 */
	List<String> keyWords(List<String> words);

	/** The number of the word by which a phrase is found first. */
	int mainWord(List<String> phrase);

	/** The words to look up before their order is checked. */
	List<String> lookupWords(List<String> phrase);

	/** @param marks where the words start that the analyzer found together, such as a verb and its particle */
	PhraseSentence sentence(String text, List<Word> words, Set<List<Integer>> marks);

	/** True if the base form of a verb stands after its noun: "Entscheidung treffen", but "make decision". */
	boolean isVerbAfterNoun();

	/** The base form as the learner reads it. */
	String written(String lemma, String pos);

}
