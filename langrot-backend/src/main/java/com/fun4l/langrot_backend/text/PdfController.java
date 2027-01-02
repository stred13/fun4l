package com.fun4l.langrot_backend.text;

import java.io.IOException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.fun4l.langrot_backend.Language;

@RestController
@RequestMapping("/api/texts")
class PdfController {

	private final PdfReader reader;

	private final TextService texts;

	private final PendingAnalysis pending;

	PdfController(PdfReader reader, TextService texts, PendingAnalysis pending) {
		this.reader = reader;
		this.texts = texts;
		this.pending = pending;
	}

	/** Returns the text without saving it. */
	@PostMapping(path = "/read-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	PdfReader.PdfText read(@RequestParam MultipartFile file) throws IOException {
		return reader.read(file.getBytes());
	}

	record LongTextRequest(
			@NotBlank(message = "must not be blank") @Size(max = PdfReader.MAX_LENGTH, message = "must have at most 500,000 characters") @Pattern(regexp = TextController.NO_NUL, message = TextController.NO_NUL_MESSAGE) String content,
			@Pattern(regexp = TextController.NO_NUL, message = TextController.NO_NUL_MESSAGE) String note,
			@Pattern(regexp = TextController.NO_NUL, message = TextController.NO_NUL_MESSAGE) String source,
			Long collectionId,
			@Pattern(regexp = Language.PATTERN, message = Language.MESSAGE) String language) {
	}

	record Saved(int parts) {
	}

	@PostMapping("/parts")
	@ResponseStatus(HttpStatus.CREATED)
	Saved saveParts(@Valid @RequestBody LongTextRequest request) {
		int parts = texts.createParts(request.language(), request.content(), request.note(), request.source(),
				request.collectionId());
		pending.start();
		return new Saved(parts);
	}

}
