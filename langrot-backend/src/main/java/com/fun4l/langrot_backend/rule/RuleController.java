package com.fun4l.langrot_backend.rule;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rules")
class RuleController {

	private final GrammarRuleRepository rules;

	RuleController(GrammarRuleRepository rules) {
		this.rules = rules;
	}

	record RuleSummary(String id, String name, String structure, String level, boolean basic) {
	}

	@GetMapping
	List<RuleSummary> list() {
		return rules.findAll(Sort.by("name"))
			.stream()
			.map(rule -> new RuleSummary(rule.getId(), rule.getName(), rule.getStructure(), rule.getLevel(),
					rule.isBasic()))
			.toList();
	}

}
