package com.fun4l.langrot_backend.text;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import com.fun4l.langrot_backend.collection.CollectionService;
import com.fun4l.langrot_backend.phrase.PhraseFinder;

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
			Instant createdAt, boolean hasCorrections, CollectionName collection, List<SentenceView> sentences) {

		static Detail of(Text text, CollectionService.Collection collection, PhraseFinder phrases) {
			return new Detail(text.getId(), text.getLanguage(), text.getContent(), text.getNote(), text.getSource(),
					text.getStatus(), text.getCreatedAt(), text.hasCorrections(),
					new CollectionName(collection.id(), collection.name()),
					text.getSentences().stream().map(sentence -> SentenceView.of(sentence, phrases)).toList());
		}

	}

	public record CollectionName(long id, String name) {
	}

	/** The analysis of a text that is not saved, so its sentences have no ids. */
	public record Preview(List<PreviewSentence> sentences) {

		static Preview of(Text text, PhraseFinder phrases) {
			return new Preview(text.getSentences().stream().map(sentence -> PreviewSentence.of(sentence, phrases)).toList());
		}

	}

	public record PreviewSentence(String text, List<WordView> words, List<RuleTag> rules,
			List<PhraseFinder.View> phrases) {

		static PreviewSentence of(Sentence sentence, PhraseFinder phrases) {
			return new PreviewSentence(sentence.getBody(), sentence.getWords().stream().map(WordView::of).toList(),
					rulesOf(sentence), phrases.find(sentence));
		}

	}

	public record SentenceView(long id, String text, List<WordView> words, List<RuleTag> rules,
			List<PhraseFinder.View> phrases) {

		static SentenceView of(Sentence sentence, PhraseFinder phrases) {
			return new SentenceView(sentence.getId(), sentence.getBody(),
					sentence.getWords().stream().map(WordView::of).toList(),
					rulesOf(sentence), phrases.find(sentence));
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
