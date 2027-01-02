import pytest

from app.analysis import analyze


@pytest.fixture(scope="session")
def rules_of():
    """Return the set of rule ids found in a text."""

    def find(text: str) -> set[str]:
        return {rule["id"] for sentence in analyze(text) for rule in sentence["rules"]}

    return find


@pytest.fixture(scope="session")
def matched_words():
    """Return the highlighted words of one rule: one list per match."""

    def find(text: str, rule_id: str, language: str = "en") -> list[list[str]]:
        found = []
        for sentence in analyze(text, language):
            for rule in sentence["rules"]:
                if rule["id"] == rule_id:
                    for match in rule["matches"]:
                        found.append([utf16_slice(sentence["text"], s) for s in match])
        return found

    return find


@pytest.fixture(scope="session")
def german_rules_of():
    """Return the set of German rule ids found in a text, without 'de-'."""

    def find(text: str) -> set[str]:
        return {rule["id"].removeprefix("de-") for s in analyze(text, "de") for rule in s["rules"]}

    return find


def utf16_slice(text: str, span: dict) -> str:
    """Cut a span the way Java and JavaScript do."""
    data = text.encode("utf-16-le")
    return data[span["start"] * 2 : span["end"] * 2].decode("utf-16-le")
