package com.fun4l.langrot_backend;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.web.servlet.ResultActions;

import com.fun4l.langrot_backend.FakeAnalyzer.Sentence;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-15 */
class PhraseTest extends IntegrationTest {

	private static final List<Map<String, String>> MEANING = List.of(Map.of("definition", "A meaning.", "example", "An example."));

	@Autowired
	@Qualifier("phraseCatalog")
	private SmartInitializingSingleton catalog;

	@BeforeEach
	void removeMyPhrases() throws Exception {
		jdbc.update("DELETE FROM ignored_suggestion");
		for (long id : jdbc.queryForList("SELECT id FROM phrase WHERE source = 'MINE' AND NOT hidden", Long.class)) {
			mvc.perform(delete("/api/phrases/{id}", id));
		}
		jdbc.update("DELETE FROM phrase WHERE source = 'MINE'");
	}

	/** The phrases that a preview finds, each with its words: "give up: gave up". */
	private List<String> found(Sentence sentence, String text) throws Exception {
		analyzer.returns(sentence);
		ResultActions preview = send(post("/api/texts/preview"), Map.of("content", text)).andExpect(status().isOk());
		List<Map<String, Object>> phrases = read(preview, "$.sentences[0].phrases");
		return phrases.stream().map(phrase -> {
			@SuppressWarnings("unchecked")
			var matches = (List<List<Map<String, Integer>>>) phrase.get("matches");
			return phrase.get("text") + ": " + String.join(" + ", matches.stream()
				.map(match -> String.join(" ", match.stream().map(s -> text.substring(s.get("start"), s.get("end"))).toList()))
				.toList());
		}).sorted().toList();
	}

	/** Each word as "form/lemma/POS", or "form/POS" if the form is the base form. */
	private static Sentence words(String text, String... words) {
		Sentence sentence = sentence(text);
		for (String word : words) {
			String[] parts = word.split("/");
			sentence.word(parts[0], parts.length == 3 ? parts[1] : parts[0].toLowerCase(), parts[parts.length - 1]);
		}
		return sentence;
	}

	private ResultActions add(String kind, String text) throws Exception {
		return send(post("/api/phrases"), Map.of("kind", kind, "text", text, "meanings", MEANING));
	}

	@Test
	void everyPhraseOfTheAppHasDefinitionsWithExamples() throws Exception {
		mvc.perform(get("/api/phrases?kind=PHRASAL_VERB")).andExpect(jsonPath("$.totalItems").value(greaterThan(1800)));
		mvc.perform(get("/api/phrases?kind=COLLOCATION")).andExpect(jsonPath("$.totalItems").value(greaterThan(400)));
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM phrase p WHERE NOT EXISTS (SELECT FROM phrase_meaning m
				  WHERE m.phrase_id = p.id AND m.definition <> '' AND m.example <> '')""", Long.class)).isZero();
		mvc.perform(get("/api/phrases?q=give up"))
			.andExpect(jsonPath("$.items[0].text").value("give up"))
			.andExpect(jsonPath("$.items[0].source").value("WIKTIONARY"));
	}

	@Test
	void findsPhrasesInAnyFormWithWordsBetween() throws Exception {
		String text = "We made a very good decision.";
		assertThat(found(words(text, "We/PRON", "made/make/VERB", "a/DET", "very/ADV", "good/ADJ", "decision/NOUN"), text))
			.containsExactly("make a decision: made decision");

		String split = "He called her back.";
		assertThat(found(words(split, "He/PRON", "called/call/VERB", "her/she/PRON", "back/ADV").rule("phrasal-verb", "called",
				"back"), split)).containsExactly("call back: called back");

		String anyone = "I did my best.";
		assertThat(found(words(anyone, "I/PRON", "did/do/VERB", "my/PRON", "best/good/NOUN"), anyone))
			.containsExactly("do one's best: did best");

		String rain = "There was heavy rain.";
		assertThat(found(words(rain, "There/PRON", "was/be/VERB", "heavy/ADJ", "rain/NOUN"), rain))
			.containsExactly("heavy rain: heavy rain");
	}

	@Test
	void findsACollocationWithALongerNounOrAnAmount() throws Exception {
		String cake = "We made a chocolate cake.";
		assertThat(found(words(cake, "We/PRON", "made/make/VERB", "a/DET", "chocolate/NOUN", "cake/NOUN"), cake))
			.containsExactly("make a cake: made cake");

		String damage = "It did a lot of damage.";
		assertThat(found(words(damage, "It/PRON", "did/do/VERB", "a/DET", "lot/NOUN", "of/ADP", "damage/NOUN"), damage))
			.containsExactly("do damage: did damage");

		String married = "They got married.";
		assertThat(found(words(married, "They/PRON", "got/get/AUX", "married/marry/VERB"), married))
			.containsExactly("get married: got married");
	}

	@Test
	void findsACollocationInThePassive() throws Exception {
		String text = "The decision was made today.";
		analyzer.returns();
		Sentence sentence = words(text, "The/DET", "decision/NOUN", "was/be/AUX");
		sentence.word("made", "make", "VERB", "Tense=Past|VerbForm=Part");
		assertThat(found(sentence, text)).containsExactly("make a decision: decision made");
	}

	@Test
	void prefersTheLongerPhrase() throws Exception {
		String text = "Get out of the car.";
		assertThat(found(words(text, "Get/VERB", "out/ADP", "of/ADP", "the/DET", "car/NOUN").rule("phrasal-verb", "Get", "out"),
				text)).containsExactly("get out of: Get out of");
	}

	@Test
	void doesNotFindWordsThatDoNotBelongTogether() throws Exception {
		String comma = "If you make it, a decision follows.";
		assertThat(found(words(comma, "If/SCONJ", "you/PRON", "make/VERB", "it/PRON", "a/DET", "decision/NOUN",
				"follows/follow/VERB"), comma)).isEmpty();

		String otherObject = "I take the bus every time.";
		assertThat(found(words(otherObject, "I/PRON", "take/VERB", "the/DET", "bus/NOUN", "every/DET", "time/NOUN"), otherObject))
			.containsExactly("take the bus: take bus");

		String go = "I have to go.";
		assertThat(found(words(go, "I/PRON", "have/VERB", "to/PART", "go/VERB"), go)).isEmpty();

		// The analyzer did not say that "up" belongs to "give".
		String farAway = "They give money up north.";
		assertThat(found(words(farAway, "They/PRON", "give/VERB", "money/NOUN", "up/ADV", "north/NOUN"), farAway)).isEmpty();

		String place = "I move in London.";
		assertThat(found(words(place, "I/PRON", "move/VERB", "in/ADP", "London/PROPN"), place)).isEmpty();
	}

	@Test
	void myPhraseIsFoundInEarlierTextsWithoutANewAnalysis() throws Exception {
		String text = "She brewed some coffee.";
		analyzer.returns(words(text, "She/PRON", "brewed/brew/VERB", "some/DET", "coffee/NOUN"));
		int textId = addText(Map.of("content", text));
		getText(textId).andExpect(jsonPath("$.sentences[0].phrases", hasSize(0)));

		analyzer.returns(words("brewed coffee", "brewed/brew/VERB", "coffee/NOUN"));
		int id = read(add("COLLOCATION", "brewed  coffee").andExpect(status().isCreated()), "$.id");
		getText(textId).andExpect(jsonPath("$.sentences[0].phrases[0].text").value("brewed coffee"))
			.andExpect(jsonPath("$.sentences[0].phrases[0].meanings[0].definition").value("A meaning."));
		mvc.perform(get("/api/phrases/{id}/sentences", id))
			.andExpect(jsonPath("$.totalItems").value(1))
			.andExpect(jsonPath("$.items[0].textId").value(textId))
			.andExpect(jsonPath("$.items[0].spans", hasSize(2)));
		mvc.perform(get("/api/phrases?source=MINE")).andExpect(jsonPath("$.items[*].id").value(contains(id)));

		mvc.perform(delete("/api/phrases/{id}", id)).andExpect(status().isNoContent());
		getText(textId).andExpect(jsonPath("$.sentences[0].phrases", hasSize(0)));
		mvc.perform(get("/api/phrases/{id}", id)).andExpect(status().isNotFound());
		add("COLLOCATION", "brewed coffee").andExpect(status().isCreated());
	}

	@Test
	void refusesPhrasesThatAreKnownOrIncomplete() throws Exception {
		analyzer.returns(words("made the decision", "made/make/VERB", "the/DET", "decision/NOUN"));
		add("COLLOCATION", "made the decision").andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail").value("You already have “make a decision”."));
		analyzer.returns(words("the coffee", "the/DET", "coffee/NOUN"));
		add("COLLOCATION", "the coffee").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value(containsString("2 to 6 words")));
		send(post("/api/phrases"), Map.of("kind", "COLLOCATION", "text", "brew coffee", "meanings", List.of()))
			.andExpect(status().isBadRequest());
		send(post("/api/phrases"), Map.of("kind", "COLLOCATION", "text", "brew coffee", "meanings",
				List.of(Map.of("definition", "A meaning.", "example", " ")))).andExpect(status().isBadRequest());
		analyzer.stop();
		add("COLLOCATION", "brew coffee").andExpect(status().isServiceUnavailable());
	}

	@Test
	void anUpdateOfTheAppKeepsWhatIEditedOrDeleted() throws Exception {
		int edited = read(mvc.perform(get("/api/phrases?q=heavy smoker")), "$.items[0].id");
		int deleted = read(mvc.perform(get("/api/phrases?q=sound asleep")), "$.items[0].id");
		long before = jdbc.queryForObject("SELECT count(*) FROM phrase", Long.class);
		send(patch("/api/phrases/{id}", edited), Map.of("meaningVi", "người nghiện thuốc lá"))
			.andExpect(jsonPath("$.meanings[0].definition").value("A person who smokes a lot."));
		send(patch("/api/phrases/{id}", edited), Map.of("meanings", MEANING))
			.andExpect(jsonPath("$.meaningVi").value("người nghiện thuốc lá"));
		mvc.perform(delete("/api/phrases/{id}", deleted)).andExpect(status().isNoContent());

		catalog.afterSingletonsInstantiated();
		mvc.perform(get("/api/phrases/{id}", edited)).andExpect(jsonPath("$.meanings[0].definition").value("A meaning."));
		mvc.perform(get("/api/phrases?q=nghien thuoc")).andExpect(jsonPath("$.totalItems").value(1));
		mvc.perform(get("/api/phrases?q=sound asleep")).andExpect(jsonPath("$.totalItems").value(0));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM phrase", Long.class)).isEqualTo(before);
	}

	@Test
	void suggestsWordsThatOftenStandTogether() throws Exception {
		for (String who : List.of("Anna", "Tom", "Mary")) {
			String text = who + " brewed a strong coffee last week.";
			analyzer.returns(words(text, who + "/PROPN", "brewed/brew/VERB", "a/DET", "strong/ADJ", "coffee/NOUN",
					"last/ADJ", "week/NOUN"));
			addText(Map.of("content", text));
		}
		// Many other words, so that the pair is not there by chance. The same sentence counts only once.
		for (int i = 0; i < 30; i++) {
			String text = "Cats" + i + " sleep" + i + " here" + i + ".";
			analyzer.returns(words(text, "Cats" + i + "/NOUN", "sleep" + i + "/VERB", "here" + i + "/ADV"));
			addText(Map.of("content", text));
		}
		for (int i = 0; i < 3; i++) {
			analyzer.returns(words("I paint walls.", "I/PRON", "paint/VERB", "walls/wall/NOUN"));
			addText(Map.of("content", "I paint walls."));
		}
		// "Strong coffee" is known already, and "last week" is too general.
		mvc.perform(get("/api/phrases/suggestions"))
			.andExpect(jsonPath("$[*].text").value(contains("brew coffee")))
			.andExpect(jsonPath("$[0].count").value(3))
			.andExpect(jsonPath("$[0].examples", hasSize(3)))
			.andExpect(jsonPath("$[0].examples[0].text").value("Anna brewed a strong coffee last week."));
		send(post("/api/phrases/suggestions/ignore"), Map.of("text", "brew coffee")).andExpect(status().isNoContent());
		mvc.perform(get("/api/phrases/suggestions")).andExpect(jsonPath("$", hasSize(0)));
	}

}
