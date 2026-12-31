package com.fun4l.langrot_backend.text;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sentences/{sentenceId}/rules")
class CorrectionController {

	private final CorrectionService corrections;

	CorrectionController(CorrectionService corrections) {
		this.corrections = corrections;
	}

	/** The matches are optional. They say which words to highlight. */
	record NewTag(@NotBlank(message = "must not be blank") String ruleId, List<@NotNull List<@NotNull Span>> matches) {
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	TextViews.RuleTag add(@PathVariable long sentenceId, @Valid @RequestBody NewTag request) {
		return corrections.add(sentenceId, request.ruleId(),
				request.matches() == null ? List.of() : request.matches());
	}

	@DeleteMapping("/{ruleId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void remove(@PathVariable long sentenceId, @PathVariable String ruleId) {
		corrections.remove(sentenceId, ruleId);
	}

}
