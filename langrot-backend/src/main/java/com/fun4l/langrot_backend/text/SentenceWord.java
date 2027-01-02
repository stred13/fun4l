package com.fun4l.langrot_backend.text;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.fun4l.langrot_backend.analyzer.Analysis;

/** Offsets are UTF-16 code units, relative to the sentence. The end is exclusive. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SentenceWord {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Sentence sentence;

	/** Copied from the text for search. */
	private String language;

	private int startOffset;

	private int endOffset;

	private String form;

	private String lemma;

	private String pos;

	private String features;

	SentenceWord(Sentence sentence, Analysis.Word word) {
		this.sentence = sentence;
		this.language = sentence.getLanguage();
		this.startOffset = word.start();
		this.endOffset = word.end();
		this.form = word.form();
		this.lemma = word.lemma();
		this.pos = word.pos();
		this.features = word.features();
	}

}
