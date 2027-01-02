package com.fun4l.langrot_backend.rule;

import java.util.List;

import com.fun4l.langrot_backend.text.Span;

/** What the API returns about rules. */
public final class RuleViews {

	private RuleViews() {
	}

	public record Summary(String id, String name, String structure, String level, boolean basic, String category,
			String subcategory, long exampleCount) {
	}

	public record Detail(String id, String language, String name, String structure, String explanationEn, String explanationVi,
			String level, boolean basic, String category, String subcategory) {

		static Detail of(GrammarRule rule) {
			return new Detail(rule.getId(), rule.getLanguage(), rule.getName(), rule.getStructure(),
					rule.getExplanationEn(), rule.getExplanationVi(), rule.getLevel(), rule.isBasic(), rule.getCategory(),
					rule.getSubcategory());
		}

	}

	/** A sentence that has the rule, with the words to highlight. */
	public record Example(long sentenceId, long textId, String text, String note, List<List<Span>> matches) {
	}

}
