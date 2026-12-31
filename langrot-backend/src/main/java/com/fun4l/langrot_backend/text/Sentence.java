package com.fun4l.langrot_backend.text;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.fun4l.langrot_backend.analyzer.Analysis;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Sentence {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Text text;

	private int position;

	private String body;

	/** Base forms, separated by spaces, for search. */
	private String lemmas;

	/** Copied from the text for search. */
	private String note;

	@OneToMany(mappedBy = "sentence", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("startOffset")
	private List<SentenceWord> words = new ArrayList<>();

	Sentence(Text text, int position, String body) {
		this.text = text;
		this.position = position;
		this.body = body;
		this.note = text.getNote();
	}

	void apply(Analysis.Sentence result) {
		words.clear();
		result.words().forEach(word -> words.add(new SentenceWord(this, word)));
		lemmas = result.words().stream().map(Analysis.Word::lemma).collect(Collectors.joining(" "));
	}

}
