package com.fun4l.langrot_backend;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-10 */
class WordGraphTest extends IntegrationTest {

	private static final Map<String, String> BASE_FORMS = Map.ofEntries(Map.entry("gave", "give"),
			Map.entry("given", "give"), Map.entry("giving", "give"), Map.entry("went", "go"), Map.entry("gone", "go"),
			Map.entry("made", "make"), Map.entry("making", "make"), Map.entry("decisions", "decision"),
			Map.entry("left", "leave"));

	/** Saves a sentence with all of its words, as the real analyzer returns them. */
	private int add(String text, String... rules) throws Exception {
		var sentence = sentence(text);
		var words = new ArrayList<>(Arrays.asList(text.replaceAll("[.,]", "").split(" ")));
		for (String word : words) {
			String lower = word.toLowerCase();
			sentence.word(word, BASE_FORMS.getOrDefault(lower, lower), List.of("up", "to").contains(lower) ? "ADP" : "X");
		}
		for (String rule : rules) {
			sentence.rule(rule, words.getFirst());
		}
		analyzer.returns(sentence);
		return read(getText(addText(Map.of("content", text))), "$.sentences[0].id");
	}

	private ResultActions graph(String words) throws Exception {
		return mvc.perform(get("/api/graph").param("words", words));
	}

	private List<String> sentencesWith(String words) throws Exception {
		return read(graph(words).andExpect(status().isOk()), "$.nodes[?(@.type == 'SENTENCE')].label");
	}

	/** The highlighted words of the first sentence. */
	private String highlighted(String words) throws Exception {
		var response = graph(words);
		String text = read(response, "$.nodes[1].label");
		List<Map<String, Integer>> spans = read(response, "$.nodes[1].highlights");
		return spans.stream().map(span -> text.substring(span.get("start"), span.get("end"))).toList().toString();
	}

	@Test
	void linksAWordToEverySentenceInAnyForm() throws Exception {
		int go = add("They go home.");
		int went = add("We went out.");
		int gone = add("He has gone.");
		add("It rains.");
		for (String form : List.of("go", "went", "GONE")) {
			graph(form).andExpect(status().isOk())
				.andExpect(jsonPath("$.nodes[*].id")
					.value(contains("word-go", "sentence-" + gone, "sentence-" + went, "sentence-" + go)))
				.andExpect(jsonPath("$.nodes[0].type").value("WORD"))
				.andExpect(jsonPath("$.nodes[0].label").value("go"))
				.andExpect(jsonPath("$.links[*].target").value(contains("word-go", "word-go", "word-go")));
		}
		assertThat(highlighted("go")).isEqualTo("[gone]");
	}

	@Test
	void findsAPhrasalVerbInEveryTenseAndWhenItIsSplit() throws Exception {
		add("She gave up smoking.");
		add("He has given it up.");
		add("They are giving the old car up.");
		add("Up to now he gave nothing.");
		add("I give money.");
		List<String> expected = List.of("They are giving the old car up.", "He has given it up.", "She gave up smoking.");
		assertThat(sentencesWith("give up")).isEqualTo(expected);
		assertThat(sentencesWith("gave up")).isEqualTo(expected);
		assertThat(highlighted("give up")).isEqualTo("[giving, up]");
	}

	@Test
	void findsACollocationInAnyOrderWithinAShortDistance() throws Exception {
		add("I made a decision.");
		add("The decision was finally made.");
		add("We are making very big and important decisions.");
		add("She made a cake before anyone knew about his decision.");
		assertThat(sentencesWith("make a decision")).containsExactly("We are making very big and important decisions.",
				"The decision was finally made.", "I made a decision.");
		assertThat(sentencesWith("the decision make")).hasSize(3);
	}

	@Test
	void highlightsTheClosestWordsAndEveryPlace() throws Exception {
		add("He made tea and made one decision.");
		assertThat(highlighted("decision make")).isEqualTo("[made, decision]");
	}

	@Test
	void selectingASentenceAddsItsRules() throws Exception {
		int id = add("We went out.", "past-simple", "phrasal-verb");
		mvc.perform(get("/api/graph").param("words", "go").param("open", "sentence-" + id))
			.andExpect(jsonPath("$.nodes[*].id")
				.value(contains("word-go", "sentence-" + id, "rule-phrasal-verb", "rule-past-simple")))
			.andExpect(jsonPath("$.links", hasSize(3)));
		mvc.perform(get("/api/graph").param("words", "go").param("open", "sentence-" + id).param("hideBasic", "true"))
			.andExpect(jsonPath("$.nodes[*].id").value(contains("word-go", "sentence-" + id, "rule-phrasal-verb")));
	}

	@Test
	void sentencesThatWereAddedByARuleAreNotLinkedToTheWord() throws Exception {
		int went = add("We went out.", "past-simple");
		int sat = add("He sat.", "past-simple");
		mvc.perform(get("/api/graph").param("words", "go").param("open", "sentence-" + went, "rule-past-simple"))
			.andExpect(jsonPath("$.nodes[*].id").value(hasItem("sentence-" + sat)))
			.andExpect(jsonPath("$.links[?(@.target == 'word-go')].sentence").value(contains("sentence-" + went)));
	}

	@Test
	void showsAtMost50Nodes() throws Exception {
		for (int i = 0; i < 52; i++) {
			add("We went " + i + ".");
		}
		graph("go").andExpect(jsonPath("$.nodes", hasSize(50))).andExpect(jsonPath("$.hidden").value(3));
	}

	@Test
	void anUnknownWordHasNoSentences() throws Exception {
		add("We went out.");
		graph("xylophone").andExpect(status().isOk()).andExpect(jsonPath("$.nodes", hasSize(1)));
		graph("go xylophone").andExpect(status().isOk()).andExpect(jsonPath("$.nodes", hasSize(1)));
		graph(" ! ").andExpect(status().isBadRequest());
		graph("one two three four five six seven").andExpect(status().isBadRequest());
		mvc.perform(get("/api/graph?words=go&ruleId=passive")).andExpect(status().isBadRequest());
	}

}
