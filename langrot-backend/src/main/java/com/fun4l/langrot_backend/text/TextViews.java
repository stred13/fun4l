package com.fun4l.langrot_backend.text;

import java.time.Instant;
import java.util.List;

/** What the API returns about texts. */
public final class TextViews {

	private TextViews() {
	}

	public record Summary(long id, String language, String content, String note, String source, TextStatus status,
			Instant createdAt) {

		static Summary of(Text text) {
			return new Summary(text.getId(), text.getLanguage(), text.getContent(), text.getNote(), text.getSource(),
					text.getStatus(), text.getCreatedAt());
		}

	}

	public record Detail(long id, String language, String content, String note, String source, TextStatus status,
			Instant createdAt, List<SentenceView> sentences) {

		static Detail of(Text text) {
			return new Detail(text.getId(), text.getLanguage(), text.getContent(), text.getNote(), text.getSource(),
					text.getStatus(), text.getCreatedAt(), text.getSentences().stream().map(SentenceView::of).toList());
		}

	}

	public record SentenceView(long id, String text, List<WordView> words) {

		static SentenceView of(Sentence sentence) {
			return new SentenceView(sentence.getId(), sentence.getBody(),
					sentence.getWords().stream().map(WordView::of).toList());
		}

	}

	public record WordView(int start, int end, String form, String lemma, String pos, String features) {

		static WordView of(SentenceWord word) {
			return new WordView(word.getStartOffset(), word.getEndOffset(), word.getForm(), word.getLemma(),
					word.getPos(), word.getFeatures());
		}

	}

}
