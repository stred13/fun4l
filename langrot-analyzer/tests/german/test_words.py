"""Base forms and offsets of German words."""

import pytest

from app.analysis import analyze
from tests.conftest import utf16_slice


@pytest.mark.parametrize(
    ("text", "form", "lemma"),
    [
        ("Du kommst heute zu spät.", "kommst", "kommen"),
        ("Hast du das gewusst?", "Hast", "haben"),
        ("Hast du das gewusst?", "gewusst", "wissen"),
        ("Du musst jetzt gehen.", "musst", "müssen"),
        ("Mach bitte das Fenster zu!", "Mach", "zumachen"),
        ("Ich stehe um sechs Uhr auf.", "stehe", "aufstehen"),
        ("Ich stehe um sechs Uhr auf.", "auf", "aufstehen"),
        ("Er macht das Licht an.", "macht", "anmachen"),
        ("Als ich ankam, regnete es.", "ankam", "ankommen"),
        ("Er hat mich angerufen.", "angerufen", "anrufen"),
        ("Er versucht aufzuhören.", "aufzuhören", "aufhören"),
        ("Hör bitte mit dem Lärm auf!", "Hör", "aufhören"),
        ("Hast du das Paket schon abgeschickt?", "abgeschickt", "abschicken"),
        ("Der Wind lässt langsam nach.", "lässt", "nachlassen"),
        ("Der Film fängt gleich an.", "fängt", "anfangen"),
        ("Es tut mir leid.", "tut", "leidtun"),
        ("Warum stattest du ihm keinen Besuch ab?", "stattest", "abstatten"),
        ("Sie kannte ihn von Anfang an.", "kannte", "kennen"),
        ("Das Haus gehört mir.", "gehört", "gehören"),
        ("Ich habe das nie gehört.", "gehört", "hören"),
        ("Die Kinder spielen im Garten.", "Kinder", "Kind"),
        ("Das Rauchen ist verboten.", "Rauchen", "Rauchen"),
    ],
)
def test_base_forms(text, form, lemma):
    [sentence] = analyze(text, "de")
    assert [w["lemma"] for w in sentence["words"] if w["form"] == form] == [lemma]


def test_both_parts_of_a_separable_verb_are_the_same_word():
    [sentence] = analyze("Ich stehe um sechs Uhr auf.", "de")
    assert [(w["form"], w["pos"]) for w in sentence["words"] if w["lemma"] == "aufstehen"] == [
        ("stehe", "VERB"),
        ("auf", "VERB"),
    ]


def test_a_command_is_a_verb():
    [sentence] = analyze("Komm bitte her!", "de")
    assert sentence["words"][0] == {
        "start": 0, "end": 4, "form": "Komm", "lemma": "herkommen", "pos": "VERB", "features": "Mood=Imp|Number=Sing|Person=2|VerbForm=Fin",
    }


def test_offsets_after_emoji():
    for sentence in analyze("😀 Ich stehe früh auf. Die Straße 🎉 ist schön.", "de"):
        spans = [s for rule in sentence["rules"] for match in rule["matches"] for s in match]
        for word in sentence["words"]:
            assert utf16_slice(sentence["text"], word) == word["form"]
        for span in spans:
            assert utf16_slice(sentence["text"], span).strip()


def test_each_language_has_its_own_rules():
    german = {rule["id"] for s in analyze("If it rains, we will stay home.", "de") for rule in s["rules"]}
    english = {rule["id"] for s in analyze("Wenn es regnet, bleiben wir zu Hause.", "en") for rule in s["rules"]}
    assert all(rule.startswith("de-") for rule in german)
    assert not any(rule.startswith("de-") for rule in english)
