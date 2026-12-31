package com.fun4l.langrot_backend.text;

import java.time.Instant;
import java.util.Comparator;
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

	/** If the text has corrections, editing its content loses them, so the learner should be warned first. */
	public record Detail(long id, String language, String content, String note, String source, TextStatus status,
			Instant createdAt, boolean hasCorrections, List<SentenceView> sentences) {

		static Detail of(Text text) {
			return new Detail(text.getId(), text.getLanguage(), text.getContent(), text.getNote(), text.getSource(),
					text.getStatus(), text.getCreatedAt(), text.hasCorrections(),
					text.getSentences().stream().map(SentenceView::of).toList());
		}

	}

	/** The analysis of a text that is not saved, so its sentences have no ids. */
	public record Preview(List<PreviewSentence> sentences) {

		static Preview of(Text text) {
			return new Preview(text.getSentences().stream().map(PreviewSentence::of).toList());
		}

	}

	public record PreviewSentence(String text, List<WordView> words, List<RuleTag> rules) {

		static PreviewSentence of(Sentence sentence) {
			return new PreviewSentence(sentence.getBody(), sentence.getWords().stream().map(WordView::of).toList(),
					rulesOf(sentence));
		}

	}

	public record SentenceView(long id, String text, List<WordView> words, List<RuleTag> rules) {

		static SentenceView of(Sentence sentence) {
			return new SentenceView(sentence.getId(), sentence.getBody(),
					sentence.getWords().stream().map(WordView::of).toList(),
					rulesOf(sentence));
		}

	}

	/** In the order of the catalog, so that rules of the same category stand together. */
	private static List<RuleTag> rulesOf(Sentence sentence) {
		return sentence.getRules()
			.stream()
			.filter(tag -> !tag.isRemoved())
			.sorted(Comparator.comparingInt(tag -> tag.getRule().getPosition()))
			.map(RuleTag::of)
			.toList();
	}

	/** A rule on a sentence. Each match lists the words to highlight together. */
	public record RuleTag(String ruleId, String name, String structure, Origin origin, List<List<Span>> matches) {

		static RuleTag of(SentenceRule tag) {
			var rule = tag.getRule();
			return new RuleTag(rule.getId(), rule.getName(), rule.getStructure(), tag.getOrigin(), tag.getSpans());
		}

	}

	public record WordView(int start, int end, String form, String lemma, String pos, String features) {

		static WordView of(SentenceWord word) {
			return new WordView(word.getStartOffset(), word.getEndOffset(), word.getForm(), word.getLemma(),
					word.getPos(), word.getFeatures());
		}

	}

}
