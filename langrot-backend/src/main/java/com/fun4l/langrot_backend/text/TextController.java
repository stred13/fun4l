package com.fun4l.langrot_backend.text;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/texts")
class TextController {

	/** PostgreSQL cannot store the NUL character. */
	static final String NO_NUL = "[^\\x00]*";

	static final String NO_NUL_MESSAGE = "must not contain a NUL character";

	private final TextService texts;

	TextController(TextService texts) {
		this.texts = texts;
	}

	/** The language is only needed without a collection, because every collection has one. */
	record NewText(
			@NotBlank(message = "must not be blank") @Size(max = TextService.MAX_LENGTH, message = "must have at most 10,000 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String content,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String note,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String source, Long collectionId,
			@Pattern(regexp = Language.PATTERN, message = Language.MESSAGE) String language) {
	}

	@PostMapping
	ResponseEntity<TextViews.Detail> create(@Valid @RequestBody NewText request) {
		var text = texts.create(request.language(), request.content(), request.note(), request.source(),
				request.collectionId());
		return ResponseEntity.created(URI.create("/api/texts/" + text.id())).body(text);
	}

	/** Only the content and the language are needed here. */
	@PostMapping("/preview")
	TextViews.Preview preview(@Valid @RequestBody NewText request) {
		return texts.preview(Language.orDefault(request.language()), request.content());
	}

	@GetMapping
	PageView<TextViews.Summary> list(@RequestParam(required = false) Long collectionId,
			@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language,
			@RequestParam(defaultValue = "0") @Min(0) int page) {
		return texts.list(collectionId, language, page);
	}

	@GetMapping("/{id}")
	TextViews.Detail get(@PathVariable long id) {
		return texts.get(id);
	}

	/** Leave a field out to keep it. Send an empty note or source to clear it. */
	record TextChanges(
			@Pattern(regexp = "(?s).*\\S.*", message = "must not be blank") @Size(max = TextService.MAX_LENGTH, message = "must have at most 10,000 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String content,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String note,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String source, Long collectionId) {
	}

	@PatchMapping("/{id}")
	TextViews.Detail edit(@PathVariable long id, @Valid @RequestBody TextChanges changes) {
		return texts.edit(id, changes.content(), changes.note(), changes.source(), changes.collectionId());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable long id) {
		texts.delete(id);
	}

	@PostMapping("/{id}/analyze")
	TextViews.Detail analyzeAgain(@PathVariable long id) {
		return texts.analyzeAgain(id);
	}

}
