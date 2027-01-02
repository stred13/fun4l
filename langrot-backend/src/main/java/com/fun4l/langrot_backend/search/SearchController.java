package com.fun4l.langrot_backend.search;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fun4l.langrot_backend.Language;

@RestController
class SearchController {

	private final SearchService search;

	SearchController(SearchService search) {
		this.search = search;
	}

	/** A query with fewer than 2 characters finds nothing. */
	@GetMapping("/api/search")
	SearchService.Results search(@RequestParam @Size(max = 200) String q,
			@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language,
			@RequestParam(required = false) String ruleId,
			@RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page) {
		return search.search(q, language, ruleId == null || ruleId.isBlank() ? null : ruleId, page);
	}

}
