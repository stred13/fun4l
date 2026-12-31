package com.fun4l.langrot_backend.text;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/texts")
class TextController {

	/** PostgreSQL cannot store the NUL character. */
	private static final String NO_NUL = "[^\\x00]*";

	private static final String NO_NUL_MESSAGE = "must not contain a NUL character";

	private final TextService texts;

	TextController(TextService texts) {
		this.texts = texts;
	}

	record NewText(
			@NotBlank(message = "must not be blank") @Size(max = 10_000, message = "must have at most 10,000 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String content,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String note,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String source) {
	}

	@PostMapping
	ResponseEntity<TextViews.Detail> create(@Valid @RequestBody NewText request) {
		var text = texts.create(request.content(), request.note(), request.source());
		return ResponseEntity.created(URI.create("/api/texts/" + text.id())).body(text);
	}

	@GetMapping
	PageView<TextViews.Summary> list(@RequestParam(defaultValue = "0") @Min(0) int page) {
		return texts.list(page);
	}

	@GetMapping("/{id}")
	TextViews.Detail get(@PathVariable long id) {
		return texts.get(id);
	}

	@PostMapping("/{id}/analyze")
	TextViews.Detail analyzeAgain(@PathVariable long id) {
		return texts.analyzeAgain(id);
	}

}
