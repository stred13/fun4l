package com.fun4l.langrot_backend.vocabulary;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A word that the learner saved. It is not linked to a text, so it stays when a text is deleted. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vocabulary {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	private Long id;

	private String language;

	private String lemma;

	private String pos;

	private String meaningEn;

	private String meaningVi;

	@Enumerated(EnumType.STRING)
	private WordStatus status;

	Vocabulary(String language, String lemma, String pos) {
		this.language = language;
		this.lemma = lemma;
		this.pos = pos;
		this.status = WordStatus.LEARNING;
	}

	void setMeanings(String english, String vietnamese) {
		meaningEn = english;
		meaningVi = vietnamese;
	}

	void setStatus(WordStatus status) {
		this.status = status;
	}

}
