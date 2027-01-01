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

import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/library")
class LibraryController {

	private final LibraryService library;

	LibraryController(LibraryService library) {
		this.library = library;
	}

	@GetMapping
	LibraryService.Overview overview() {
		return library.overview();
	}

	@PostMapping("/sources/{id}")
	@ResponseStatus(HttpStatus.ACCEPTED)
	LibraryService.Overview download(@PathVariable String id) {
		library.startDownload(id);
		return library.overview();
	}

	@PostMapping("/analyze")
	@ResponseStatus(HttpStatus.ACCEPTED)
	LibraryService.Overview analyze() {
		library.continueAnalysis();
		return library.overview();
	}

	@GetMapping("/items")
	PageView<LibraryService.ItemView> items(@RequestParam(required = false) LibrarySource.Type type,
			@RequestParam(required = false) String topic, @RequestParam(required = false) String ruleId,
			@RequestParam(required = false) @Size(max = 100) @Pattern(regexp = "[^\\x00]*") String phrase,
			@RequestParam(defaultValue = "0") @Min(0) int page) {
		return library.find(type, topic, ruleId, phrase, page);
	}

	record Saved(long textId) {
	}

	@PostMapping("/items/{id}/save")
	Saved save(@PathVariable long id, @RequestParam(required = false) Long collectionId) {
		return new Saved(library.saveToTexts(id, collectionId));
	}

}
