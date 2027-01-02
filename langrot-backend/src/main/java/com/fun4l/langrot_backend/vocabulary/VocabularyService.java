package com.fun4l.langrot_backend.vocabulary;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.text.Sentence;
import com.fun4l.langrot_backend.text.Span;
import com.fun4l.langrot_backend.web.PageView;

@Service
@Transactional
public class VocabularyService {

	private static final int PAGE_SIZE = 20;

	private final VocabularyRepository words;

	VocabularyService(VocabularyRepository words) {
		this.words = words;
	}

	public record WordView(long id, String language, String lemma, String pos, String meaningEn, String meaningVi, WordStatus status) {

		static WordView of(Vocabulary word) {
			return new WordView(word.getId(), word.getLanguage(), word.getLemma(), word.getPos(),
					word.getMeaningEn(), word.getMeaningVi(), word.getStatus());
		}

	}

	/** A sentence with the word in any form. The spans are the places of the word. */
	public record WordSentence(long sentenceId, long textId, String text, String note, List<Span> spans) {
	}

	public WordView save(String language, String lemma, String pos, String meaningEn, String meaningVi) {
		if (words.existsByLanguageAndLemmaAndPos(language, lemma, pos)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already saved this word.");
		}
		var word = new Vocabulary(language, lemma, pos);
		setMeanings(word, meaningEn, meaningVi);
		return WordView.of(words.save(word));
	}

	@Transactional(readOnly = true)
	public PageView<WordView> list(String language, WordStatus status, String lemma, String pos, int page) {
		return PageView.of(words.find(language, status, lemma, pos, PageRequest.of(page, PAGE_SIZE)).map(WordView::of));
	}

	@Transactional(readOnly = true)
	public WordView get(long id) {
		return WordView.of(find(id));
	}

	/** Null leaves a field as it is, and a blank meaning is cleared. */
	public WordView edit(long id, String meaningEn, String meaningVi, WordStatus status) {
		Vocabulary word = find(id);
		setMeanings(word, meaningEn == null ? word.getMeaningEn() : meaningEn,
				meaningVi == null ? word.getMeaningVi() : meaningVi);
		if (status != null) {
			word.setStatus(status);
		}
		return WordView.of(word);
	}

	public void delete(long id) {
		words.delete(find(id));
	}

	@Transactional(readOnly = true)
	public PageView<WordSentence> sentences(long id, int page) {
		Vocabulary word = find(id);
		return PageView.of(words
			.findSentences(word.getLanguage(), word.getLemma(), word.getPos(), PageRequest.of(page, PAGE_SIZE))
			.map(sentence -> new WordSentence(sentence.getId(), sentence.getText().getId(), sentence.getBody(),
					sentence.getNote(), spansOf(word, sentence))));
	}

	private static List<Span> spansOf(Vocabulary word, Sentence sentence) {
		return sentence.getWords()
			.stream()
			.filter(w -> w.getLemma().equals(word.getLemma()) && w.getPos().equals(word.getPos()))
			.map(w -> new Span(w.getStartOffset(), w.getEndOffset()))
			.toList();
	}

	private static void setMeanings(Vocabulary word, String english, String vietnamese) {
		String en = english == null || english.isBlank() ? null : english.strip();
		String vi = vietnamese == null || vietnamese.isBlank() ? null : vietnamese.strip();
		if (en == null && vi == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter an English or a Vietnamese meaning.");
		}
		word.setMeanings(en, vi);
	}

	private Vocabulary find(long id) {
		return words.findById(id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
					"There is no saved word with id " + id + "."));
	}

}
