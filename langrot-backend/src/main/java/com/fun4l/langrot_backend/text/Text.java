package com.fun4l.langrot_backend.text;

import java.time.Instant;
import java.util.ArrayList;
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

	@OneToMany(mappedBy = "text", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("position")
	private List<Sentence> sentences = new ArrayList<>();

	public Text(String language, String content, String note, String source) {
		this.language = language;
		this.content = content;
		this.note = note;
		this.source = source;
		this.status = TextStatus.PENDING;
		this.createdAt = Instant.now();
	}

	void apply(Analysis analysis, Map<String, GrammarRule> catalog) {
		sentences.clear();
		for (Analysis.Sentence result : analysis.sentences()) {
			var sentence = new Sentence(this, sentences.size(), result.text());
			sentence.apply(result, catalog);
			sentences.add(sentence);
		}
		status = TextStatus.ANALYZED;
	}

	/** A text that was analyzed before keeps its earlier result. */
	void analysisFailed() {
		if (status == TextStatus.PENDING) {
			status = TextStatus.FAILED;
		}
	}

}
