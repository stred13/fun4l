package com.fun4l.langrot_backend.collection;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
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
import com.fun4l.langrot_backend.collection.CollectionService.Collection;

@RestController
@RequestMapping("/api/collections")
class CollectionController {

	private final CollectionService collections;

	CollectionController(CollectionService collections) {
		this.collections = collections;
	}

	record Name(
			@NotBlank(message = "must not be blank") @Size(max = 100, message = "must have at most 100 characters") @Pattern(regexp = "[^\\x00]*", message = "must not contain a NUL character") String name) {
	}

	record NewCollection(
			@NotBlank(message = "must not be blank") @Size(max = 100, message = "must have at most 100 characters") @Pattern(regexp = "[^\\x00]*", message = "must not contain a NUL character") String name,
			@Pattern(regexp = Language.PATTERN, message = Language.MESSAGE) String language) {
	}

	@GetMapping
	List<Collection> list(@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		return collections.list(language);
	}

	@PostMapping
	ResponseEntity<Collection> add(@Valid @RequestBody NewCollection request) {
		Collection collection = collections.add(request.name(), Language.orDefault(request.language()));
		return ResponseEntity.created(URI.create("/api/collections/" + collection.id())).body(collection);
	}

	@GetMapping("/{id}")
	Collection get(@PathVariable long id) {
		return collections.get(id);
	}

	@PatchMapping("/{id}")
	Collection rename(@PathVariable long id, @Valid @RequestBody Name request) {
		return collections.rename(id, request.name());
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable long id, @RequestParam(defaultValue = "MOVE") CollectionService.Texts texts) {
		collections.delete(id, texts);
	}

}
