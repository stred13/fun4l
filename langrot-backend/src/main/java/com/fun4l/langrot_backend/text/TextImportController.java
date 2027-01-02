package com.fun4l.langrot_backend.text;

import java.io.IOException;

import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.Language;
import com.fun4l.langrot_backend.text.TextImportService.Duplicates;

@RestController
@RequestMapping("/api/texts")
class TextImportController {

	private static final long MAX_BYTES = 5L * 1024 * 1024;

	private final TextImportService imports;

	private final PendingAnalysis pending;

	TextImportController(TextImportService imports, PendingAnalysis pending) {
		this.imports = imports;
		this.pending = pending;
	}

	/** Saves the notes at once and analyzes them in the background. */
	@PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	TextImportService.Result importFile(@RequestParam MultipartFile file,
			@RequestParam(defaultValue = "SKIP") Duplicates duplicates,
			@RequestParam(required = false) Long collectionId,
			@RequestParam(required = false) @Pattern(regexp = Language.PATTERN) String language) throws IOException {
		if (file.getSize() > MAX_BYTES) {
			throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file is too large. The limit is 5 MB.");
		}
		var result = imports.importFile(file.getBytes(), duplicates, collectionId, language);
		pending.start();
		return result;
	}

	@GetMapping("/pending")
	PendingAnalysis.State pending(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		return pending.state(language);
	}

	/** Analyzes the texts of all languages. The answer is about one of them. */
	@PostMapping("/pending/analyze")
	@ResponseStatus(HttpStatus.ACCEPTED)
	PendingAnalysis.State analyzePending(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		pending.start();
		return pending.state(language);
	}

}
