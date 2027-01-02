package com.fun4l.langrot_backend;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import com.fun4l.langrot_backend.rule.RuleCatalog;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class RuleCatalogTest extends IntegrationTest {

	@Autowired
	RuleCatalog catalog;

	/** The tables in the spec are the source of truth for the ids, the categories and which rules are basic. */
	@ParameterizedTest
	@CsvSource({ "en, 53", "de, 50" })
	void hasExactlyTheRulesOfTheSpecInTheirCategories(String language, int count) throws IOException {
		var spec = new ArrayList<String>();
		String category = "";
		String languageOfTable = "en";
		for (String line : Files.readAllLines(Path.of("../docs/SPEC.md"))) {
			if (line.equals("### German rules")) {
				languageOfTable = "de";
			}
			else if (!languageOfTable.equals(language)) {
				continue;
			}
			else if (line.startsWith("#### ")) {
				category = line.substring(5);
			}
			else if (line.matches("\\| `[a-z0-9-]+` \\|.*\\|( yes)? \\|")) {
				spec.add(category + " / " + (language.equals("de") ? "de-" : "") + line.split("`")[1] + (line.endsWith("| yes |") ? " basic" : ""));
			}
		}
		assertThat(spec).hasSize(count);
		assertThat(jdbc.queryForList("""
				SELECT category || coalesce(': ' || subcategory, '') || ' / ' || id || CASE WHEN basic THEN ' basic' ELSE '' END
				FROM grammar_rule WHERE language = ? ORDER BY position
				""", String.class, language)).containsExactlyElementsOf(spec);
	}

	@Test
	void theApiReturnsTheCategoriesInOrder() throws Exception {
		mvc.perform(get("/api/rules"))
			.andExpect(jsonPath("$[0].id").value("present-simple"))
			.andExpect(jsonPath("$[0].category").value("Tenses"))
			.andExpect(jsonPath("$[0].subcategory").value("Present"))
			.andExpect(jsonPath("$[?(@.id == 'passive')].subcategory").value(contains(nullValue())));
		mvc.perform(get("/api/rules/past-simple")).andExpect(jsonPath("$.subcategory").value("Past"));
	}

	@Test
	void theRulesOfASentenceHaveTheOrderOfTheCatalog() throws Exception {
		analyzer.returns(sentence("We went home.").rule("quantifier", "home").rule("passive", "went").rule("past-simple", "went"));
		getText(addText(Map.of("content", "We went home.")))
			.andExpect(jsonPath("$.sentences[0].rules[*].ruleId").value(contains("past-simple", "passive", "quantifier")));
	}

	@Test
	void explanationsHaveTwoToFourSentences() {
		for (String column : List.of("explanation_en", "explanation_vi")) {
			assertThat(jdbc.queryForList("SELECT " + column + " FROM grammar_rule", String.class))
				.allSatisfy(text -> assertThat(text.split("(?<=[.?!])\\s+")).hasSizeBetween(2, 4));
		}
	}

	@Test
	void updatesTheRulesButKeepsEditedExplanations() {
		String edited = "SELECT explanation_vi FROM grammar_rule WHERE id = 'passive'";
		String original = jdbc.queryForObject(edited, String.class);
		try {
			jdbc.update("UPDATE grammar_rule SET explanation_vi = 'Của tôi' WHERE id = 'passive'");
			jdbc.update("DELETE FROM grammar_rule WHERE id = 'gerund'");
			jdbc.update("UPDATE grammar_rule SET category = '', position = 0, name = 'Old' WHERE id = 'passive'");
			catalog.update();
			assertThat(jdbc.queryForObject("SELECT name || '/' || category FROM grammar_rule WHERE id = 'passive'",
					String.class))
				.isEqualTo("Passive/Passive and causative");
			assertThat(jdbc.queryForObject(edited, String.class)).isEqualTo("Của tôi");
			assertThat(jdbc.queryForObject("SELECT count(*) FROM grammar_rule WHERE id = 'gerund'", Long.class))
				.isEqualTo(1);
		}
		finally {
			jdbc.update("UPDATE grammar_rule SET explanation_vi = ? WHERE id = 'passive'", original);
		}
	}

}
