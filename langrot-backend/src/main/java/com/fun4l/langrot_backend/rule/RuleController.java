package com.fun4l.langrot_backend.rule;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/rules")
class RuleController {

	private final RuleService rules;

	RuleController(RuleService rules) {
		this.rules = rules;
	}

	/** Leave an explanation out to keep it. */
	record Explanations(
			@Pattern(regexp = "(?s)[^\\x00]*\\S[^\\x00]*", message = "must not be blank") String explanationEn,
			@Pattern(regexp = "(?s)[^\\x00]*\\S[^\\x00]*", message = "must not be blank") String explanationVi) {
	}

	@GetMapping
	List<RuleViews.Summary> list(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		return rules.list(language);
	}

	@GetMapping("/{id}")
	RuleViews.Detail get(@PathVariable String id) {
		return rules.get(id);
	}

	@PatchMapping("/{id}")
	RuleViews.Detail edit(@PathVariable String id, @Valid @RequestBody Explanations changes) {
		return rules.edit(id, changes.explanationEn(), changes.explanationVi());
	}

	@GetMapping("/{id}/sentences")
	PageView<RuleViews.Example> examples(@PathVariable String id,
			@RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page) {
		return rules.examples(id, page);
	}

}
