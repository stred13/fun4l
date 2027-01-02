package com.fun4l.langrot_backend.rule;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.web.PageView;

@Service
public class RuleService {

	private static final int PAGE_SIZE = 20;

	private final GrammarRuleRepository rules;

	RuleService(GrammarRuleRepository rules) {
		this.rules = rules;
	}

	public List<RuleViews.Summary> list(String language) {
		return rules.findAllWithExampleCount(language);
	}

	public RuleViews.Detail get(String id) {
		return RuleViews.Detail.of(find(id));
	}

	/** Null leaves an explanation as it is. */
	@Transactional
	public RuleViews.Detail edit(String id, String explanationEn, String explanationVi) {
		GrammarRule rule = find(id);
		rule.explain(explanationEn == null ? rule.getExplanationEn() : explanationEn,
				explanationVi == null ? rule.getExplanationVi() : explanationVi);
		return RuleViews.Detail.of(rule);
	}

	@Transactional(readOnly = true)
	public PageView<RuleViews.Example> examples(String id, int page) {
		find(id);
		return PageView.of(rules.findExamples(id, PageRequest.of(page, PAGE_SIZE))
			.map(tag -> new RuleViews.Example(tag.getSentence().getId(), tag.getSentence().getText().getId(),
					tag.getSentence().getBody(), tag.getSentence().getNote(), tag.getSpans())));
	}

	private GrammarRule find(String id) {
		return rules.findById(id)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no rule with id " + id + "."));
	}

}
