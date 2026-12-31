"""Sentences, words and offsets."""

import pytest

from app.analysis import analyze
from tests.conftest import utf16_slice


def spans_of(sentence):
    yield from sentence["words"]
    for rule in sentence["rules"]:
        for match in rule["matches"]:
            yield from match


@pytest.mark.parametrize(
    "text",
    [
        "She has lived in Helsinki since 2019.",
        "😀 She has lived in Helsinki since 2019.",
        "She has 😀👩‍👩‍👧 lived in Helsinki. He called her back 🎉 yesterday.",
        "  Tôi học tiếng Anh. She doesn’t like tea.\r\nHe left.  ",
    ],
)
def test_word_offsets_cut_out_the_word(text):
    for sentence in analyze(text):
        assert sentence["text"] in text
        for word in sentence["words"]:
            assert utf16_slice(sentence["text"], word) == word["form"]
        for span in spans_of(sentence):
            assert 0 <= span["start"] < span["end"] <= len(sentence["text"].encode("utf-16-le")) // 2


def test_emoji_counts_as_two_units():
    text = "My friend 😀 has lived in Helsinki since 2019."
    [sentence] = analyze(text)
    lived = next(w for w in sentence["words"] if w["form"] == "lived")
    assert lived["start"] == text.index("lived") + 1
    assert lived["end"] == lived["start"] + 5


def test_rule_offsets_after_emoji(matched_words):
    assert matched_words("My friend 😀 has lived in Helsinki since 2019.", "present-perfect") == [["has", "lived"]]


def test_offsets_restart_in_each_sentence():
    first, second = analyze("I like tea 😀. She has lived in Helsinki since 2019.")[-2:]
    assert second["text"] == "She has lived in Helsinki since 2019."
    lived = next(w for w in second["words"] if w["form"] == "lived")
    assert (lived["start"], lived["end"]) == (8, 13)


def test_word_details():
    [sentence] = analyze("She has lived in Helsinki since 2019.")
    assert sentence["words"][2] == {
        "start": 8, "end": 13, "form": "lived", "lemma": "live", "pos": "VERB",
        "features": "Aspect=Perf|Tense=Past|VerbForm=Part",
    }


def test_curly_apostrophes_work_like_straight_ones():
    curly, straight = analyze("She isn’t here. She isn't here.")
    assert curly["rules"] == straight["rules"]
    assert [w["lemma"] for w in curly["words"]] == [w["lemma"] for w in straight["words"]]
    assert curly["words"][2]["form"] == "n’t"


def test_words_leave_out_punctuation_and_emoji():
    [sentence] = analyze("Yes, she left!")
    assert [w["form"] for w in sentence["words"]] == ["Yes", "she", "left"]


def test_blank_line_ends_a_sentence():
    assert [s["text"] for s in analyze("My holiday\n\nWe visited Rome.")] == ["My holiday", "We visited Rome."]


def test_a_single_line_break_does_not_end_a_sentence():
    assert [s["text"] for s in analyze("We visited\nRome in May.")] == ["We visited\nRome in May."]


@pytest.mark.parametrize("text", ["", "   ", "\n\n \t\n"])
def test_blank_text(text):
    assert analyze(text) == []
