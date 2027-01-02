package com.fun4l.langrot_backend.phrase;

import java.util.List;
import java.util.regex.Pattern;

import com.fun4l.langrot_backend.phrase.PhraseMatcher.Word;

/** A sentence in which phrases are searched. Each language has its own rules for the order of the words. */
interface PhraseSentence {

	/** A phrase does not go across these marks. */
	Pattern BREAK = Pattern.compile("[.,;:!?()\"\u201C\u201D\u201E\u2014]");

	String text();

	List<Word> words();

	/**
	 * The numbers of the words that make the phrase. Empty if it is not there.
	 * @param i the number of the word that has the phrase's main word, see {@link PhraseMatcher}
	 */
	List<Integer> places(Phrase phrase, int i);

	default boolean hasBreak(int from, int to) {
		return BREAK.matcher(text().substring(words().get(from).span().end(), words().get(to).span().start())).find();
	}

}
