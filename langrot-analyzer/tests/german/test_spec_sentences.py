"""The required German sentences of docs/SPEC.md, section 6. The set must be equal. The prefix "de-" is left out."""

import pytest

CASES = [
    ("Ich wohne seit drei Jahren in Helsinki.", "praesens present-since"),
    ("Gestern habe ich einen Brief geschrieben.", "perfekt inversion"),
    ("Als ich ankam, hatte der Film schon begonnen.", "time-clause praeteritum plusquamperfekt inversion"),
    ("Morgen werde ich meine Eltern besuchen.", "futur-1 inversion"),
    ("Bis Freitag werde ich das Buch gelesen haben.", "futur-2 inversion"),
    ("Das hättest du mir sagen sollen.", "konjunktiv-2-past modal-verb dative-object inversion"),
    ("Wenn es regnet, bleiben wir zu Hause.", "conditional-real praesens inversion"),
    ("Wenn ich mehr Zeit hätte, würde ich Finnisch lernen.", "conditional-unreal konjunktiv-2 komparativ inversion"),
    ("Wenn ich das gewusst hätte, wäre ich früher gekommen.", "conditional-unreal-past konjunktiv-2-past komparativ inversion"),
    ("Er sagte, er habe keine Zeit.", "praeteritum konjunktiv-1 negation"),
    ("Das Haus wurde 1920 gebaut.", "passiv"),
    ("Das Problem ist schon gelöst worden.", "passiv perfekt"),
    ("Die Tür ist geschlossen.", "zustandspassiv"),
    ("Der Mann, der nebenan wohnt, ist Arzt.", "relativsatz praesens"),
    ("Ich weiß nicht, ob er heute kommt.", "praesens indirect-question negation"),
    ("Obwohl es kalt war, gingen wir spazieren.", "contrast-clause praeteritum inversion"),
    ("Sie spart Geld, um ein Auto zu kaufen.", "praesens purpose-clause"),
    ("Trotz des Regens gehen wir spazieren.", "praesens genitive-preposition inversion"),
    ("Ich stehe jeden Tag um sechs Uhr auf.", "praesens separable-verb"),
    ("Er versucht, mit dem Rauchen aufzuhören.", "praesens zu-infinitive separable-verb verb-preposition"),
    ("Ich freue mich auf das Wochenende.", "praesens reflexive-verb verb-preposition"),
    ("Ich lege das Buch auf den Tisch.", "praesens two-way-preposition"),
    ("Das Auto meines Bruders ist neu.", "praesens genitive"),
    ("Das ist das beste Buch, das ich je gelesen habe.", "praesens superlativ adjective-ending relativsatz perfekt"),
    ("Je mehr ich lerne, desto besser verstehe ich dich.", "je-desto praesens komparativ inversion"),
    ("Kannst du mir bitte helfen?", "yes-no-question modal-verb dative-object"),
    ("Wo hast du das gekauft?", "w-question perfekt"),
    ("Mach bitte das Fenster zu!", "imperativ separable-verb"),
]


@pytest.mark.parametrize(("sentence", "expected"), CASES, ids=[c[0] for c in CASES])
def test_exact_rules(german_rules_of, sentence, expected):
    assert german_rules_of(sentence) == set(expected.split())
