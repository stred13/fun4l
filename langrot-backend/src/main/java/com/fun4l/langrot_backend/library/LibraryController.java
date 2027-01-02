package com.fun4l.langrot_backend.library;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/library")
class LibraryController {

	private final LibraryService library;

	LibraryController(LibraryService library) {
		this.library = library;
	}

	@GetMapping
	LibraryService.Overview overview(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		return library.overview(language);
	}

	@PostMapping("/sources/{id}")
	@ResponseStatus(HttpStatus.ACCEPTED)
	LibraryService.Overview download(@PathVariable String id) {
		return library.overview(library.startDownload(id));
	}

	/** Analyzes the items of all languages. The answer is about one of them. */
	@PostMapping("/analyze")
	@ResponseStatus(HttpStatus.ACCEPTED)
	LibraryService.Overview analyze(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		library.continueAnalysis();
		return library.overview(language);
	}

	@GetMapping("/items")
	PageView<LibraryService.ItemView> items(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language,
			@RequestParam(required = false) LibrarySource.Type type,
			@RequestParam(required = false) String topic, @RequestParam(required = false) String ruleId,
			@RequestParam(required = false) @Size(max = 100) @Pattern(regexp = "[^\\x00]*") String phrase,
			@RequestParam(defaultValue = "0") @Min(0) int page) {
		return library.find(language, type, topic, ruleId, phrase, page);
	}

	record Saved(long textId) {
	}

	@PostMapping("/items/{id}/save")
	Saved save(@PathVariable long id, @RequestParam(required = false) Long collectionId) {
		return new Saved(library.saveToTexts(id, collectionId));
	}

}
