package com.fun4l.langrot_backend.search;

import java.util.List;

import com.fun4l.langrot_backend.web.PageView;

/** The only way to search, so that another search engine can replace the current one. */
public interface SearchService {

	/**
	 * @param query plain words, never a query language
	 * @param language finds only sentences, rules and words of this language
	 * @param ruleId shows only sentences with this rule, or null for all
	 * @param page the page of sentences, starting at 0
	 */
	Results search(String query, String language, String ruleId, int page);

	/** @param similarOnly nothing matched, so the sentences only contain similar words */
	record Results(PageView<SentenceHit> sentences, boolean similarOnly, List<RuleHit> rules,
			List<VocabularyHit> vocabulary) {
	}

	record SentenceHit(long id, long textId, String text, String note) {
	}

	record RuleHit(String id, String name, String structure) {
	}

	record VocabularyHit(long id, String lemma, String pos, String meaningEn, String meaningVi, String status) {
	}

}
