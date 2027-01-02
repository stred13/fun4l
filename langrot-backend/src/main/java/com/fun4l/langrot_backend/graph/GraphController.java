package com.fun4l.langrot_backend.graph;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.fun4l.langrot_backend.Language;

@RestController
class GraphController {

	private final GraphService graph;

	private final PhraseSearch phrases;

	GraphController(GraphService graph, PhraseSearch phrases) {
		this.graph = graph;
		this.phrases = phrases;
	}

	/**
	 * Give a sentence, a rule, or a word or phrase to start from. The answer also has the neighbors of the nodes in "open",
	 * which are node ids from an earlier answer. Only a word or phrase needs the language.
	 */
	@GetMapping("/api/graph")
	Graph graph(@RequestParam(required = false) Long sentenceId, @RequestParam(required = false) String ruleId,
			@RequestParam(required = false) @Size(max = 100) String words,
			@RequestParam(defaultValue = "") @Size(max = GraphService.MAX_NODES) List<@Pattern(
					regexp = "sentence-\\d{1,18}|rule-.+") String> open,
			@RequestParam(defaultValue = "false") boolean hideBasic,
			@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		if (Stream.of(sentenceId, ruleId, words).filter(Objects::nonNull).count() != 1) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give one of sentenceId, ruleId and words.");
		}
		List<NodeId> others = open.stream().map(NodeId::parse).toList();
		if (words != null) {
			return graph.build(phrases.find(words, language), others, hideBasic);
		}
		var opened = new ArrayList<NodeId>();
		opened.add(sentenceId != null ? NodeId.sentence(sentenceId) : NodeId.rule(ruleId));
		opened.addAll(others);
		return graph.build(opened, hideBasic);
	}

	/** All sentences of the language, or the ones that use at least one of the rules. */
	@GetMapping("/api/graph/sentences")
	Graph sentences(@RequestParam(defaultValue = "50") @Min(1) @Max(GraphService.MAX_SENTENCES) int limit,
			@RequestParam(defaultValue = "") @Size(max = 100) List<String> rule,
			@RequestParam(defaultValue = Language.DEFAULT) @Pattern(regexp = Language.PATTERN) String language) {
		return graph.overview(language, rule, limit);
	}

}
