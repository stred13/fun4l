package com.fun4l.langrot_backend.phrase;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
import com.fun4l.langrot_backend.phrase.Phrase.Kind;
import com.fun4l.langrot_backend.phrase.Phrase.Meaning;
import com.fun4l.langrot_backend.phrase.Phrase.Source;
import com.fun4l.langrot_backend.web.PageView;

@RestController
@RequestMapping("/api/phrases")
class PhraseController {

	/** PostgreSQL cannot store the NUL character. */
	private static final String NO_NUL = "[^\\x00]*";

	private static final String NO_NUL_MESSAGE = "must not contain a NUL character";

	private final PhraseService phrases;

	private final PhraseSuggestions suggestions;

	PhraseController(PhraseService phrases, PhraseSuggestions suggestions) {
		this.phrases = phrases;
		this.suggestions = suggestions;
	}

	record MeaningInput(
			@NotBlank(message = "must not be blank") @Size(max = 500, message = "must have at most 500 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String definition,
			@NotBlank(message = "must not be blank") @Size(max = 500, message = "must have at most 500 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String example) {

		static List<Meaning> toMeanings(List<MeaningInput> inputs) {
			return inputs == null ? null
					: inputs.stream().map(input -> new Meaning(input.definition(), input.example())).toList();
		}

	}

	record NewPhrase(@NotNull(message = "must be chosen") Kind kind,
			@NotBlank(message = "must not be blank") @Size(max = 100, message = "must have at most 100 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String text,
			@NotNull(message = "must not be missing") @Size(min = 1, max = 10, message = "must have 1 to 10 entries") List<@Valid @NotNull MeaningInput> meanings,
			@Size(max = 500, message = "must have at most 500 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String meaningVi,
			@Pattern(regexp = Language.PATTERN, message = Language.MESSAGE) String language) {
	}

	/** Leave a field out to keep it. Send an empty Vietnamese meaning to clear it. */
	record PhraseChanges(
			@Size(min = 1, max = 10, message = "must have 1 to 10 entries") List<@Valid @NotNull MeaningInput> meanings,
			@Size(max = 500, message = "must have at most 500 characters") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String meaningVi) {
	}

	record Ignored(
			@NotBlank(message = "must not be blank") @Size(max = 200, message = "is too long") @Pattern(regexp = NO_NUL, message = NO_NUL_MESSAGE) String text,
			@Pattern(regexp = Language.PATTERN, message = Language.MESSAGE) String language) {
	}

	@GetMapping
	PageView<Phrase> list(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language,
			@RequestParam(required = false) Kind kind, @RequestParam(required = false) Source source,
			@RequestParam(required = false) @Pattern(regexp = NO_NUL) String q,
			@RequestParam(defaultValue = "0") @Min(0) int page) {
		return phrases.list(language, kind, source, q, page);
	}

	@PostMapping
	ResponseEntity<Phrase> add(@Valid @RequestBody NewPhrase request) {
		Phrase phrase = phrases.add(Language.orDefault(request.language()), request.kind(), request.text(),
				MeaningInput.toMeanings(request.meanings()), request.meaningVi());
		return ResponseEntity.created(URI.create("/api/phrases/" + phrase.id())).body(phrase);
	}

	@GetMapping("/{id}")
	Phrase get(@PathVariable long id) {
		return phrases.get(id);
	}

	@PatchMapping("/{id}")
	Phrase edit(@PathVariable long id, @Valid @RequestBody PhraseChanges changes) {
		return phrases.edit(id, MeaningInput.toMeanings(changes.meanings()), changes.meaningVi());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable long id) {
		phrases.delete(id);
	}

	@GetMapping("/{id}/sentences")
	PageView<PhraseService.Example> sentences(@PathVariable long id, @RequestParam(defaultValue = "0") @Min(0) int page) {
		return phrases.sentences(id, page);
	}

	@GetMapping("/suggestions")
	List<PhraseSuggestions.Suggestion> suggestions(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		return suggestions.find(language);
	}

	@PostMapping("/suggestions/ignore")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void ignore(@Valid @RequestBody Ignored request) {
		suggestions.ignore(Language.orDefault(request.language()), request.text());
	}

}
