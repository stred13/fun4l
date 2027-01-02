package com.fun4l.langrot_backend;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

import com.fun4l.langrot_backend.FakeAnalyzer.Sentence;

import static com.fun4l.langrot_backend.FakeAnalyzer.sentence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** US-19 */
class GermanPhraseTest extends IntegrationTest {

	private static final List<Map<String, String>> MEANING = List.of(Map.of("definition", "A meaning.", "example", "Ein Satz."));

	private static final String FINITE = "VerbForm=Fin";

	private static final String PARTICIPLE = "VerbForm=Part";

	@BeforeEach
	void removeMyPhrases() throws Exception {
		jdbc.update("DELETE FROM text");
		jdbc.update("DELETE FROM ignored_suggestion");
		for (long id : jdbc.queryForList("SELECT id FROM phrase WHERE source = 'MINE' AND NOT hidden", Long.class)) {
			mvc.perform(delete("/api/phrases/{id}", id));
		}
		jdbc.update("DELETE FROM phrase WHERE source = 'MINE'");
	}

	/** Each word as "form/lemma/POS", or "form/POS". A "+" after VERB or AUX means finite, a "*" a participle. */
	private static Sentence words(String text, String... words) {
		Sentence sentence = sentence(text);
		for (String word : words) {
			String[] parts = word.split("/");
			String pos = parts[parts.length - 1];
			sentence.word(parts[0], parts.length == 3 ? parts[1] : parts[0].toLowerCase(), pos.replaceAll("[+*]", ""),
					pos.endsWith("+") ? FINITE : pos.endsWith("*") ? PARTICIPLE : "");
		}
		return sentence;
	}

	/** The phrases that a preview finds, each with its words: "aufstehen: stehe auf". */
	private List<String> found(String text, Sentence sentence) throws Exception {
		analyzer.returns(sentence);
		List<Map<String, Object>> phrases = read(send(post("/api/texts/preview"), Map.of("content", text, "language", "de"))
			.andExpect(status().isOk()), "$.sentences[0].phrases");
		return phrases.stream().map(phrase -> {
			@SuppressWarnings("unchecked")
			var matches = (List<List<Map<String, Integer>>>) phrase.get("matches");
			return phrase.get("text") + ": " + String.join(" + ", matches.stream()
				.map(match -> String.join(" ", match.stream().map(s -> text.substring(s.get("start"), s.get("end"))).toList()))
				.toList());
		}).sorted().toList();
	}

	private ResultActions add(String kind, String text) throws Exception {
		return send(post("/api/phrases"), Map.of("kind", kind, "text", text, "meanings", MEANING, "language", "de"));
	}

	private static Sentence aufstehen() {
		return words("Ich stehe um sechs Uhr auf.", "Ich/PRON", "stehe/aufstehen/VERB+", "um/ADP", "sechs/NUM",
				"Uhr/Uhr/NOUN", "auf/aufstehen/VERB").rule("de-separable-verb", "stehe", "auf");
	}

	private static Sentence freuen() {
		return words("Ich freue mich auf das Wochenende.", "Ich/PRON", "freue/freuen/VERB+", "mich/ich/PRON", "auf/ADP",
				"das/der/DET", "Wochenende/Wochenende/NOUN").rule("de-verb-preposition", "freue", "auf");
	}

	@ParameterizedTest
	@CsvSource({ "SEPARABLE_VERB, 500", "VERB_PREPOSITION, 150", "COLLOCATION, 200" })
	void theAppHasGermanPhrasesWithDefinitionsAndExamples(String kind, int atLeast) throws Exception {
		mvc.perform(get("/api/phrases?language=de").param("kind", kind))
			.andExpect(jsonPath("$.totalItems").value(greaterThanOrEqualTo(atLeast)));
		mvc.perform(get("/api/phrases?language=de&q=aufstehen"))
			.andExpect(jsonPath("$.items[0].text").value("aufstehen"))
			.andExpect(jsonPath("$.items[0].meanings[0].definition").value("To get out of bed."));
		mvc.perform(get("/api/phrases?q=aufstehen")).andExpect(jsonPath("$.totalItems").value(0));
	}

	@Test
	void aVerbWithAPrepositionSaysWhichCaseFollows() {
		assertThat(jdbc.queryForList("""
				SELECT p.text || ': ' || m.definition FROM phrase p JOIN phrase_meaning m ON m.phrase_id = p.id
				WHERE p.kind = 'VERB_PREPOSITION' AND p.source = 'APP'""", String.class)).isNotEmpty()
			.allMatch(phrase -> phrase.matches(".* (\\S+): .*\\(\\1 \\+ (accusative|dative)\\)\\."));
	}

	@Test
	void findsASeparableVerbInEveryForm() throws Exception {
		assertThat(found("Ich stehe um sechs Uhr auf.", aufstehen())).containsExactly("aufstehen: stehe auf");
		String one = "Sie ist spät aufgestanden.";
		assertThat(found(one, words(one, "Sie/PRON", "ist/sein/AUX+", "spät/ADV", "aufgestanden/aufstehen/VERB*")))
			.containsExactly("aufstehen: aufgestanden");
		String noun = "Das Aufstehen ist schwer.";
		assertThat(found(noun, words(noun, "Das/der/DET", "Aufstehen/Aufstehen/NOUN", "ist/sein/AUX+", "schwer/ADJ"))).isEmpty();
	}

	@Test
	void findsAVerbWithItsPreposition() throws Exception {
		assertThat(found("Ich freue mich auf das Wochenende.", freuen())).containsExactly("sich freuen auf: freue auf");
		String da = "Worauf hat er gewartet?";
		assertThat(found(da, words(da, "Worauf/ADV", "hat/haben/AUX+", "er/PRON", "gewartet/warten/VERB*")
			.rule("de-verb-preposition", "gewartet", "Worauf"))).containsExactly("warten auf: Worauf gewartet");
		// The particle stands at the end. The shorter "teilnehmen" is not listed.
		String split = "Ich nehme am Kurs teil.";
		assertThat(found(split, words(split, "Ich/PRON", "nehme/teilnehmen/VERB+", "am/an/ADP", "Kurs/Kurs/NOUN",
				"teil/teilnehmen/VERB")
			.rule("de-verb-preposition", "nehme", "teil", "am")
			.rule("de-separable-verb", "nehme", "teil"))).containsExactly("teilnehmen an: nehme am teil");
		// A place, so the analyzer does not give the rule.
		String place = "Ich warte auf dem Bahnhof.";
		assertThat(found(place, words(place, "Ich/PRON", "warte/warten/VERB+", "auf/ADP", "dem/der/DET", "Bahnhof/Bahnhof/NOUN")))
			.isEmpty();
	}

	@Test
	void findsACollocationBeforeAndAfterTheVerb() throws Exception {
		String after = "Sie trifft morgen mit ihrem Chef eine wichtige Entscheidung.";
		assertThat(found(after, words(after, "Sie/PRON", "trifft/treffen/VERB+", "morgen/ADV", "mit/ADP", "ihrem/ihr/DET",
				"Chef/Chef/NOUN", "eine/ein/DET", "wichtige/wichtig/ADJ", "Entscheidung/Entscheidung/NOUN")))
			.containsExactly("eine Entscheidung treffen: trifft Entscheidung");
		String before = "Die Entscheidung wurde gestern getroffen.";
		assertThat(found(before, words(before, "Die/der/DET", "Entscheidung/Entscheidung/NOUN", "wurde/werden/AUX+",
				"gestern/ADV", "getroffen/treffen/VERB*"))).containsExactly("eine Entscheidung treffen: Entscheidung getroffen");
		String sein = "Ich bin der Meinung, dass es regnet.";
		assertThat(found(sein, words(sein, "Ich/PRON", "bin/sein/AUX+", "der/DET", "Meinung/Meinung/NOUN", "dass/SCONJ",
				"es/PRON", "regnet/regnen/VERB+"))).containsExactly("der Meinung sein: bin Meinung");
	}

	@Test
	void doesNotFindWordsThatDoNotBelongTogether() throws Exception {
		String comma = "Wenn er sie trifft, fällt eine Entscheidung.";
		assertThat(found(comma, words(comma, "Wenn/SCONJ", "er/PRON", "sie/PRON", "trifft/treffen/VERB+", "fällt/fallen/VERB+",
				"eine/ein/DET", "Entscheidung/Entscheidung/NOUN"))).isEmpty();
		String helper = "Er hat Angst bekommen.";
		assertThat(found(helper, words(helper, "Er/PRON", "hat/haben/AUX+", "Angst/Angst/NOUN", "bekommen/VERB*")))
			.containsExactly("Angst bekommen: Angst bekommen");
		String two = "Er hat Zeit und macht Tee und die Pause beginnt.";
		assertThat(found(two, words(two, "Er/PRON", "hat/haben/AUX+", "Zeit/Zeit/NOUN", "und/CCONJ", "macht/machen/VERB+",
				"Tee/Tee/NOUN", "und/CCONJ", "die/der/DET", "Pause/Pause/NOUN", "beginnt/beginnen/VERB+")))
			.containsExactly("Zeit haben: hat Zeit");
	}

	@Test
	void thePageOfAPhraseListsMySentences() throws Exception {
		analyzer.returns(aufstehen());
		addText(Map.of("content", "Ich stehe um sechs Uhr auf.", "language", "de"));
		analyzer.returns(words("Ich warte darauf.", "Ich/PRON", "warte/warten/VERB+", "darauf/ADV").rule("de-verb-preposition",
				"warte", "darauf"));
		addText(Map.of("content", "Ich warte darauf.", "language", "de"));
		for (var phrase : Map.of("aufstehen", "Ich stehe um sechs Uhr auf.", "warten auf", "Ich warte darauf.").entrySet()) {
			List<Integer> ids = read(mvc.perform(get("/api/phrases?language=de").param("q", phrase.getKey())),
					"$.items[?(@.text == '" + phrase.getKey() + "')].id");
			mvc.perform(get("/api/phrases/{id}/sentences", ids.getFirst()))
				.andExpect(jsonPath("$.items[*].text").value(contains(phrase.getValue())))
				.andExpect(jsonPath("$.items[0].spans.length()").value(2));
		}
	}

	@Test
	void iCanAddGermanPhrases() throws Exception {
		analyzer.returns(words("Ich feile an dem Text herum.", "Ich/PRON", "feile/herumfeilen/VERB+", "an/ADP", "dem/der/DET",
				"Text/Text/NOUN", "herum/herumfeilen/VERB"));
		int text = addText(Map.of("content", "Ich feile an dem Text herum.", "language", "de"));
		add("SEPARABLE_VERB", "herumfeilen").andExpect(status().isCreated()).andExpect(jsonPath("$.language").value("de"));
		getText(text).andExpect(jsonPath("$.sentences[0].phrases[*].text").value(contains("herumfeilen")));
		add("VERB_PREPOSITION", "herumfeilen an").andExpect(status().isCreated());
		getText(text).andExpect(jsonPath("$.sentences[0].phrases[*].text").value(contains("herumfeilen an")));

		add("SEPARABLE_VERB", "stehe auf").andExpect(status().isBadRequest());
		add("SEPARABLE_VERB", "aufstehen").andExpect(status().isConflict());
		add("VERB_PREPOSITION", "warten").andExpect(status().isBadRequest());
		add("VERB_PREPOSITION", "sich freuen auf").andExpect(status().isConflict());
		add("PHRASAL_VERB", "give in").andExpect(status().isBadRequest());
		send(post("/api/phrases"), Map.of("kind", "SEPARABLE_VERB", "text", "aufstehen", "meanings", MEANING))
			.andExpect(status().isBadRequest());
	}

	@Test
	void suggestsNounsWithTheVerbBehindThem() throws Exception {
		for (String who : List.of("Anna", "Tom", "Ute")) {
			String text = who + " gießt die Tomaten.";
			analyzer.returns(words(text, who + "/" + who + "/PROPN", "gießt/gießen/VERB+", "die/der/DET", "Tomaten/Tomate/NOUN"));
			addText(Map.of("content", text, "language", "de"));
		}
		analyzer.returns(words("Ich will Tomaten gießen.", "Ich/PRON", "will/wollen/AUX+", "Tomaten/Tomate/NOUN", "gießen/VERB"));
		addText(Map.of("content", "Ich will Tomaten gießen.", "language", "de"));
		for (int i = 0; i < 40; i++) {
			String text = "Satz" + i + " ist wort" + i + ".";
			analyzer.returns(words(text, "Satz" + i + "/PROPN", "ist/sein/AUX+", "wort" + i + "/ADJ"));
			addText(Map.of("content", text, "language", "de"));
		}
		mvc.perform(get("/api/phrases/suggestions?language=de"))
			.andExpect(jsonPath("$[*].text").value(contains("Tomate gießen")))
			.andExpect(jsonPath("$[0].count").value(4));
		mvc.perform(get("/api/phrases/suggestions")).andExpect(jsonPath("$[*].text").value(empty()));
		send(post("/api/phrases/suggestions/ignore"), Map.of("text", "Tomate gießen", "language", "de"))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/phrases/suggestions?language=de")).andExpect(jsonPath("$").value(empty()));
	}

}
