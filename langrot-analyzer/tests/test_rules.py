"""New sentences for each rule: some must match it, similar ones must not."""

import pytest

from app.rules import RULES

# rule id: (sentences that must match, similar sentences that must not)
CASES = {
    "present-simple": (
        ["My brother works in a bank.", "She doesn't like tea.", "Do you speak English?"],
        ["My brother worked in a bank.", "My brother is working in a bank.", "He can swim."],
    ),
    "present-continuous": (
        ["The children are playing outside.", "Why is he laughing?"],
        ["The children were playing outside.", "We are going to buy a car.", "The film is boring."],
    ),
    "past-simple": (
        ["We visited Rome in May.", "Did he call?", "They didn't open the door."],
        ["We have visited Rome.", "We visit Rome every May.", "The door was opened by a guard."],
    ),
    "past-continuous": (
        ["The dogs were barking all night."],
        ["The dogs are barking.", "The dogs barked all night.", "She was going to call you."],
    ),
    "present-perfect": (
        ["They have finished their homework.", "He's never eaten sushi."],
        ["They had finished their homework.", "They have a big house.", "They have been working all day."],
    ),
    "present-perfect-continuous": (
        ["She has been studying since noon.", "How long have you been living here?"],
        ["She has studied since noon.", "She had been studying since noon.", "She is studying now."],
    ),
    "past-perfect": (
        ["The train had left before we arrived.", "He had been waiting for an hour."],
        ["The train has left.", "We had a small garden.", "The train left before noon."],
    ),
    "future-will": (
        ["I will help you tomorrow.", "She won't come to the party.", "They'll arrive soon."],
        ["I would help you.", "He wrote a will last year.", "I can help you tomorrow."],
    ),
    "be-going-to": (
        ["We are going to buy a car.", "She was going to call you.", "Is he going to sell the house?"],
        ["We are going to the beach.", "We are planning to buy a car.", "She goes to school by bus."],
    ),
    "modal-verb": (
        ["You must wear a helmet.", "Can you swim?", "She'd like some water."],
        ["I will wear a helmet.", "You wear a helmet.", "He opened a can of soup."],
    ),
    "passive": (
        ["The window was broken by the storm.", "Many cars are made in Japan."],
        ["The storm broke the window.", "The storm has broken the window.", "The boy was hungry."],
    ),
    "conditional-0": (
        ["If you mix blue and yellow, you get green."],
        ["If you call me, I will come.", "I don't know if he lives here.", "When you heat water, it boils."],
    ),
    "conditional-1": (
        ["If you study hard, you will pass the exam.", "We can go out if you finish early."],
        ["If you studied hard, you would pass the exam.", "I wonder if she will come.", "If you press this button, the door opens."],
    ),
    "conditional-2": (
        ["If she lived closer, we would meet more often.", "I would buy a boat if I won the lottery."],
        ["If she lives closer, we will meet.", "If she had called, I would have answered.", "He asked if I would help."],
    ),
    "conditional-3": (
        ["If they had left earlier, they would have caught the train.", "She might have passed if she had studied."],
        ["If they left earlier, they would catch the train.", "They would have liked the film.", "If they had known, they would be here."],
    ),
    "relative-clause": (
        ["The woman who called you is my aunt.", "The car which he bought is red.", "The film we saw was long."],
        ["I think that he is right.", "Who called you?", "She said that the car was red."],
    ),
    "comparative": (
        ["My bag is heavier than yours.", "This exercise is more difficult."],
        ["My bag is heavy.", "My bag is the heaviest.", "This exercise is very difficult."],
    ),
    "superlative": (
        ["Mount Everest is the highest mountain.", "It was the most interesting lesson."],
        ["This mountain is higher.", "This mountain is high.", "It costs at least ten euros."],
    ),
    "gerund": (
        ["Swimming is good for you.", "She left without saying goodbye.", "They avoided answering the question."],
        ["She is swimming in the lake.", "The building is old.", "The man standing there is my uncle."],
    ),
    "verb-to-infinitive": (
        ["She wants to learn Spanish.", "They forgot to lock the door."],
        ["We are going to learn Spanish.", "She went to school.", "She can learn Spanish.",
         "It is getting harder to find a quiet place."],
    ),
    "phrasal-verb": (
        ["He turned off the light.", "Please turn it off.", "She put her coat on."],
        ["He walked up the hill.", "The cat is on the table.", "She called her mother."],
    ),
}

POSITIVE = [(rule, s) for rule, (good, _) in CASES.items() for s in good]
NEGATIVE = [(rule, s) for rule, (_, bad) in CASES.items() for s in bad]


def test_every_rule_has_enough_examples():
    assert list(CASES) == list(RULES)
    assert len(RULES) == 21
    for good, bad in CASES.values():
        assert len(good) >= 1 and len(bad) >= 2


@pytest.mark.parametrize(("rule", "sentence"), POSITIVE)
def test_matches(rules_of, rule, sentence):
    assert rule in rules_of(sentence)


@pytest.mark.parametrize(("rule", "sentence"), NEGATIVE)
def test_does_not_match(rules_of, rule, sentence):
    assert rule not in rules_of(sentence)


@pytest.mark.parametrize(
    ("sentence", "expected"),
    [
        ("I'd gone home.", {"past-perfect"}),
        ("I'd have gone home.", {"modal-verb"}),
        ("He's been working.", {"present-perfect-continuous"}),
        ("It's made in Italy.", {"passive"}),
        ("The cake is being made.", {"present-continuous", "passive"}),
        ("She has washed and dried it.", {"present-perfect"}),
        ("He has to be told.", {"present-simple", "verb-to-infinitive", "passive"}),
        ("If they had known, they would be here.", {"past-perfect", "modal-verb"}),
    ],
)
def test_short_and_combined_verb_forms(rules_of, sentence, expected):
    assert rules_of(sentence) == expected


@pytest.mark.parametrize(
    ("rule", "sentence", "expected"),
    [
        ("present-perfect", "She has lived in Helsinki since 2019.", [["has", "lived"]]),
        ("present-simple", "She doesn't like tea.", [["does", "like"]]),
        ("phrasal-verb", "You should call her back.", [["call", "back"]]),
        ("be-going-to", "I am going to visit my parents.", [["am", "going", "to", "visit"]]),
        ("conditional-1", "If it rains, we will stay home.", [["If", "rains", "will", "stay"]]),
        ("relative-clause", "The report that Anna wrote has been sent.", [["that", "wrote"]]),
        ("relative-clause", "This is the best book I have ever read.", [["have", "read"]]),
        ("passive", "The report that Anna wrote has been sent.", [["been", "sent"]]),
        ("comparative", "This exercise is more difficult.", [["more", "difficult"]]),
        ("past-simple", "He opened the door and closed the window.", [["opened"], ["closed"]]),
    ],
)
def test_highlighted_words(matched_words, rule, sentence, expected):
    assert matched_words(sentence, rule) == expected
