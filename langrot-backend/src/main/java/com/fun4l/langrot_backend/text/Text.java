package com.fun4l.langrot_backend.text;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.fun4l.langrot_backend.analyzer.Analysis;
import com.fun4l.langrot_backend.rule.GrammarRule;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Text {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	private Long id;

	private String language;

	private String content;

	private String note;

	private String source;

	@Enumerated(EnumType.STRING)
	private TextStatus status;

	private Instant createdAt;

	private Long collectionId;

	@OneToMany(mappedBy = "text", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("position")
	private List<Sentence> sentences = new ArrayList<>();

	public Text(String language, String content, String note, String source, Long collectionId) {
		this.language = language;
		this.content = content;
		this.note = note;
		this.source = source;
		this.collectionId = collectionId;
		this.status = TextStatus.PENDING;
		this.createdAt = Instant.now();
	}

	void setNote(String note) {
		this.note = note;
		sentences.forEach(sentence -> sentence.setNote(note));
	}

	void setSource(String source) {
		this.source = source;
	}

	void setCollectionId(Long collectionId) {
		this.collectionId = collectionId;
	}

	/** The old sentences no longer fit, so they go, together with their corrections. */
	void replaceContent(String content) {
		this.content = content;
		sentences.clear();
		status = TextStatus.PENDING;
	}

	boolean hasCorrections() {
		return sentences.stream().flatMap(sentence -> sentence.getRules().stream()).anyMatch(SentenceRule::isCorrection);
	}

	void apply(Analysis analysis, Map<String, GrammarRule> catalog) {
		var earlier = new ArrayList<>(sentences);
		var current = new ArrayList<Sentence>();
		for (Analysis.Sentence result : analysis.sentences()) {
			Sentence sentence = takeSameSentence(earlier, result.text());
			if (sentence == null) {
				sentence = new Sentence(this, result.text());
				sentences.add(sentence);
			}
			sentence.apply(result, current.size(), catalog);
			current.add(sentence);
		}
		sentences.removeAll(earlier);
		sentences.sort(Comparator.comparingInt(Sentence::getPosition));
		status = TextStatus.ANALYZED;
	}

	/** The corrections belong to a sentence, so a sentence that is still there must keep its row. */
	private static Sentence takeSameSentence(List<Sentence> earlier, String body) {
		for (var sentences = earlier.iterator(); sentences.hasNext();) {
			Sentence sentence = sentences.next();
			if (sentence.getBody().equals(body)) {
				sentences.remove();
				return sentence;
			}
		}
		return null;
	}

	/** A text that was analyzed before keeps its earlier result. */
	void analysisFailed() {
		if (status == TextStatus.PENDING) {
			status = TextStatus.FAILED;
		}
	}

}
