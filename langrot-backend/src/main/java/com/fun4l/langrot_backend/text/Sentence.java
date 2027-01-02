package com.fun4l.langrot_backend.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import com.fun4l.langrot_backend.rule.GrammarRule;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Sentence {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Text text;

	/** Copied from the text for search. */
	private String language;

	private int position;

	private String body;

	/** Base forms, separated by spaces, for search. */
	private String lemmas;

	/** Copied from the text for search. */
	private String note;

	@OneToMany(mappedBy = "sentence", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("startOffset")
	private List<SentenceWord> words = new ArrayList<>();

	@OneToMany(mappedBy = "sentence", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<SentenceRule> rules = new ArrayList<>();

	Sentence(Text text, String body) {
		this.text = text;
		this.language = text.getLanguage();
		this.body = body;
		this.note = text.getNote();
	}

	void setNote(String note) {
		this.note = note;
	}

	void apply(Analysis.Sentence result, int position, Map<String, GrammarRule> catalog) {
		this.position = position;
		words.clear();
		result.words().forEach(word -> words.add(new SentenceWord(this, word)));
		lemmas = result.words().stream().map(Analysis.Word::lemma).collect(Collectors.joining(" "));
		replaceAutomaticRules(result.rules(), catalog);
	}

	/** Leaves the learner's corrections alone: rules added by hand and rules that were removed. */
	private void replaceAutomaticRules(List<Analysis.Rule> found, Map<String, GrammarRule> catalog) {
		var foundIds = found.stream().map(Analysis.Rule::id).collect(Collectors.toSet());
		rules.removeIf(tag -> !tag.isCorrection() && !foundIds.contains(tag.getRule().getId()));
		for (Analysis.Rule result : found) {
			GrammarRule rule = catalog.get(result.id());
			if (rule == null) {
				continue;
			}
			findRule(rule.getId()).ifPresentOrElse(tag -> {
				if (!tag.isCorrection()) {
					tag.setSpans(result.matches());
				}
			}, () -> rules.add(new SentenceRule(this, rule, result.matches(), Origin.AUTO)));
		}
	}

	/** Returns nothing if the sentence already shows this rule. */
	Optional<SentenceRule> addManually(GrammarRule rule, List<List<Span>> matches) {
		Optional<SentenceRule> existing = findRule(rule.getId());
		if (existing.isEmpty()) {
			var tag = new SentenceRule(this, rule, matches, Origin.MANUAL);
			rules.add(tag);
			return Optional.of(tag);
		}
		return existing.filter(SentenceRule::isRemoved).map(tag -> {
			tag.addBack(matches);
			return tag;
		});
	}

	/** Returns false if the sentence does not show this rule. */
	boolean removeRule(String ruleId) {
		Optional<SentenceRule> shown = findRule(ruleId).filter(tag -> !tag.isRemoved());
		shown.ifPresent(SentenceRule::remove);
		return shown.isPresent();
	}

	private Optional<SentenceRule> findRule(String ruleId) {
		return rules.stream().filter(tag -> tag.getRule().getId().equals(ruleId)).findFirst();
	}

}
