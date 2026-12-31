"""The required sentences of docs/SPEC.md, section 6. The set must be equal."""

import pytest

CASES = [
    ("If I had known, I would have come earlier.", "conditional-3 past-perfect modal-verb modal-perfect comparative"),
    ("If it rains, we will stay home.", "conditional-1 future-will present-simple"),
    ("If I had more time, I would learn German.", "conditional-2 modal-verb past-simple comparative"),
    ("If you heat ice, it melts.", "conditional-0 present-simple"),
    ("The report that Anna wrote has been sent.", "relative-clause passive present-perfect past-simple"),
    ("She has lived in Helsinki since 2019.", "present-perfect"),
    ("I have been waiting for two hours.", "present-perfect-continuous"),
    ("I was cooking when he called me.", "past-continuous past-simple time-clause"),
    ("They are building a new school.", "present-continuous"),
    ("I am going to visit my parents.", "be-going-to"),
    ("This is the best book I have ever read.", "superlative present-perfect relative-clause present-simple"),
    ("Learning Finnish is harder than I expected.", "gerund comparative present-simple past-simple"),
    ("He decided to give up smoking.", "verb-to-infinitive phrasal-verb gerund past-simple"),
    ("You should call her back.", "modal-verb phrasal-verb"),
    ("The house was built in 1920.", "passive"),
    ("I enjoy reading books that make me think.", "gerund relative-clause present-simple make-let"),
    ("The man who lives next door is a doctor.", "relative-clause present-simple"),
    ("Your order will be delivered tomorrow.", "passive future-will"),
]


@pytest.mark.parametrize(("sentence", "expected"), CASES, ids=[c[0] for c in CASES])
def test_exact_rules(rules_of, sentence, expected):
    assert rules_of(sentence) == set(expected.split())
