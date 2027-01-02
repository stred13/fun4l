package com.fun4l.langrot_backend.rule;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GrammarRule {

	/** A slug such as past-perfect or de-perfekt, the same as in the analyzer. */
	@Id
	private String id;

	private String language;

	private String name;

	private String structure;

	private String explanationEn;

	private String explanationVi;

	private String level;

	/** Basic rules are so common that the graph can hide them. */
	private boolean basic;

	/** For example Tenses. */
	private String category;

	/** For example Past, or null if the category has no parts. */
	private String subcategory;

	/** The order in the catalog of the language. */
	private int position;

	/** Takes over everything that the learner cannot edit. */
	void updateFrom(GrammarRule catalog) {
		name = catalog.name;
		structure = catalog.structure;
		level = catalog.level;
		basic = catalog.basic;
		category = catalog.category;
		subcategory = catalog.subcategory;
		position = catalog.position;
	}

	void explain(String english, String vietnamese) {
		explanationEn = english;
		explanationVi = vietnamese;
	}

}
