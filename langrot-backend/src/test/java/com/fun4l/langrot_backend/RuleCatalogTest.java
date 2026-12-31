package com.fun4l.langrot_backend;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fun4l.langrot_backend.rule.RuleCatalog;

import static org.assertj.core.api.Assertions.assertThat;

class RuleCatalogTest extends IntegrationTest {

	@Autowired
	RuleCatalog catalog;

	/** The table in the spec is the source of truth for the ids and for which rules are basic. */
	@Test
	void hasExactlyTheRulesOfTheSpec() throws IOException {
		List<String> spec = Files.readAllLines(Path.of("../docs/SPEC.md"))
			.stream()
			.filter(line -> line.matches("\\| `[a-z0-9-]+` \\|.*\\|( yes)? \\|"))
			.map(line -> line.split("`")[1] + (line.endsWith("| yes |") ? " basic" : ""))
			.toList();
		assertThat(spec).hasSize(21);
		assertThat(jdbc.queryForList("SELECT id || CASE WHEN basic THEN ' basic' ELSE '' END FROM grammar_rule",
				String.class))
			.containsExactlyInAnyOrderElementsOf(spec);
	}

	@Test
	void explanationsHaveTwoToFourSentences() {
		for (String column : List.of("explanation_en", "explanation_vi")) {
			assertThat(jdbc.queryForList("SELECT " + column + " FROM grammar_rule", String.class))
				.allSatisfy(text -> assertThat(text.split("(?<=[.?!])\\s+")).hasSizeBetween(2, 4));
		}
	}

	@Test
	void addsMissingRulesButKeepsEditedExplanations() {
		String edited = "SELECT explanation_vi FROM grammar_rule WHERE id = 'passive'";
		String original = jdbc.queryForObject(edited, String.class);
		try {
			jdbc.update("UPDATE grammar_rule SET explanation_vi = 'Của tôi' WHERE id = 'passive'");
			jdbc.update("DELETE FROM grammar_rule WHERE id = 'gerund'");
			catalog.addMissingRules();
			assertThat(jdbc.queryForObject(edited, String.class)).isEqualTo("Của tôi");
			assertThat(jdbc.queryForObject("SELECT count(*) FROM grammar_rule WHERE id = 'gerund'", Long.class))
				.isEqualTo(1);
		}
		finally {
			jdbc.update("UPDATE grammar_rule SET explanation_vi = ? WHERE id = 'passive'", original);
		}
	}

}
