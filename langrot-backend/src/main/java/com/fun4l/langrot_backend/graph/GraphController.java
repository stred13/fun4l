package com.fun4l.langrot_backend.graph;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class GraphController {

	private final GraphService graph;

	GraphController(GraphService graph) {
		this.graph = graph;
	}

	/**
	 * Give either a sentence or a rule to start from. The answer also has the neighbors of the nodes in "open", which are
	 * node ids from an earlier answer.
	 */
	@GetMapping("/api/graph")
	Graph graph(@RequestParam(required = false) Long sentenceId, @RequestParam(required = false) String ruleId,
			@RequestParam(defaultValue = "") @Size(max = GraphService.MAX_NODES) List<@Pattern(
					regexp = "sentence-\\d{1,18}|rule-.+") String> open,
			@RequestParam(defaultValue = "false") boolean hideBasic) {
		if ((sentenceId == null) == (ruleId == null)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give either sentenceId or ruleId.");
		}
		var opened = new ArrayList<NodeId>();
		opened.add(sentenceId != null ? NodeId.sentence(sentenceId) : NodeId.rule(ruleId));
		open.stream().map(NodeId::parse).forEach(opened::add);
		return graph.build(opened, hideBasic);
	}

}
