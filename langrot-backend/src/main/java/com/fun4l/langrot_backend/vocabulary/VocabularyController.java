package com.fun4l.langrot_backend.vocabulary;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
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
import com.fun4l.langrot_backend.vocabulary.VocabularyService.WordSentence;
import com.fun4l.langrot_backend.vocabulary.VocabularyService.WordView;
import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/vocabulary")
class VocabularyController {

	/** PostgreSQL cannot store the NUL character. */
	private static final String NO_NUL = "[^\\x00]*";

	private static final String NO_NUL_MESSAGE = "must not contain a NUL character";

	private final VocabularyService vocabulary;

	VocabularyController(VocabularyService vocabulary) {
		this.vocabulary = vocabulary;
	}

	record NewWord(
			@NotBlank(message = "must not be blank") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String lemma,
			@NotBlank(message = "must not be blank") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String pos,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String meaningEn,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String meaningVi,
			@Pattern(regexp = Language.PATTERN, message = Language.MESSAGE) String language) {
	}

	/** Leave a field out to keep it. Send an empty meaning to clear it. */
	record WordChanges(@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String meaningEn,
			@Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String meaningVi, WordStatus status) {
	}

	@PostMapping
	ResponseEntity<WordView> save(@Valid @RequestBody NewWord word) {
		var saved = vocabulary.save(Language.orDefault(word.language()), word.lemma(), word.pos(), word.meaningEn(),
				word.meaningVi());
		return ResponseEntity.created(URI.create("/api/vocabulary/" + saved.id())).body(saved);
	}

	@GetMapping
	PageView<WordView> list(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language,
			@RequestParam(required = false) WordStatus status,
			@RequestParam(required = false) String lemma, @RequestParam(required = false) String pos,
			@RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page) {
		return vocabulary.list(language, status, lemma, pos, page);
	}

	@GetMapping("/{id}")
	WordView get(@PathVariable long id) {
		return vocabulary.get(id);
	}

	@PatchMapping("/{id}")
	WordView edit(@PathVariable long id, @Valid @RequestBody WordChanges changes) {
		return vocabulary.edit(id, changes.meaningEn(), changes.meaningVi(), changes.status());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable long id) {
		vocabulary.delete(id);
	}

	@GetMapping("/{id}/sentences")
	PageView<WordSentence> sentences(@PathVariable long id,
			@RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page) {
		return vocabulary.sentences(id, page);
	}

}
