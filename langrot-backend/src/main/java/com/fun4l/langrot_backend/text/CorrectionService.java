package com.fun4l.langrot_backend.text;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.rule.GrammarRule;
import com.fun4l.langrot_backend.rule.GrammarRuleRepository;

/** Rules that the learner adds to a sentence or removes from it. */
@Service
public class CorrectionService {

	private final TextRepository texts;

	private final SentenceRepository sentences;

	private final GrammarRuleRepository rules;

	CorrectionService(TextRepository texts, SentenceRepository sentences, GrammarRuleRepository rules) {
		this.texts = texts;
		this.sentences = sentences;
		this.rules = rules;
	}

	@Transactional
	public TextViews.RuleTag add(long sentenceId, String ruleId, List<List<Span>> matches) {
		Sentence sentence = lockedSentence(sentenceId);
		GrammarRule rule = rules.findById(ruleId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
					"There is no rule with id " + ruleId + "."));
		if (!rule.getLanguage().equals(sentence.getLanguage())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The rule is for another language.");
		}
		int length = sentence.getBody().length();
		if (!matches.stream()
			.allMatch(match -> !match.isEmpty() && match.stream()
				.allMatch(span -> 0 <= span.start() && span.start() < span.end() && span.end() <= length))) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "matches must lie inside the sentence");
		}
		SentenceRule tag = sentence.addManually(rule, matches)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The sentence already has this rule."));
		return TextViews.RuleTag.of(tag);
	}

	@Transactional
	public void remove(long sentenceId, String ruleId) {
		if (!lockedSentence(sentenceId).removeRule(ruleId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The sentence does not have the rule " + ruleId + ".");
		}
	}

	private Sentence lockedSentence(long id) {
		// Lock first and read the sentence after that, because an analysis may be replacing it.
		return sentences.findTextId(id)
			.flatMap(texts::findForUpdate)
			.flatMap(text -> sentences.findById(id))
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
					"There is no sentence with id " + id + "."));
	}

}
