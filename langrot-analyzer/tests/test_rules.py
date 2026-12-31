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
        ["The train had left before we arrived.", "The door had been closed."],
        ["He had been waiting for an hour.", "The train has left.", "We had a small garden.", "The train left before noon."],
    ),
    "future-will": (
        ["I will help you tomorrow.", "She won't come to the party.", "They'll arrive soon."],
        ["I would help you.", "He wrote a will last year.", "She will be working tomorrow."],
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
    "past-perfect-continuous": (
        ["He had been waiting for an hour.", "They'd been arguing before I came in."],
        ["He has been waiting for an hour.", "He had waited for an hour.", "He was waiting."],
    ),
    "used-to": (
        ["I used to live in Hanoi.", "Did you use to play chess?", "She didn't use to like fish."],
        ["I am used to living in Hanoi.", "This knife is used to cut bread.", "He used a pen to write it."],
    ),
    "future-continuous": (
        ["This time tomorrow we will be flying to Rome.", "She'll be waiting for you."],
        ["She will wait for you.", "The house will be sold.", "She is waiting for you."],
    ),
    "future-perfect": (
        ["By June I will have finished the course.", "The work will have been done by then."],
        ["I will finish the course.", "I have finished the course.", "I will have a coffee."],
    ),
    "future-perfect-continuous": (
        ["In May I will have been working here for ten years."],
        ["I have been working here for ten years.", "I will be working here.", "I will have worked here."],
    ),
    "modal-perfect": (
        ["You should have told me.", "He must have missed the bus.", "It might have been stolen."],
        ["You should tell me.", "He has missed the bus.", "You must have a ticket.", "They will have left."],
    ),
    "have-to": (
        ["I have to go now.", "She had to work late.", "Do we have to pay?", "They've got to leave."],
        ["I have a lot to do.", "She has a car.", "I want to go now."],
    ),
    "be-able-to": (
        ["She is able to run ten miles.", "We weren't able to open it.", "I will be able to help you."],
        ["She can run ten miles.", "He is an able student.", "She is happy to run."],
    ),
    "had-better": (
        ["You had better see a doctor.", "We'd better not wait."],
        ["She had better grades than me.", "I feel better.", "You had to see a doctor."],
    ),
    "would-rather": (
        ["I would rather stay at home.", "She'd rather drink tea."],
        ["I would like to stay at home.", "The film was rather long.", "I would stay at home."],
    ),
    "conditional-mixed": (
        ["If I had studied medicine, I would be a doctor now.", "If she were braver, she would have said something."],
        ["If I had studied, I would have passed.", "If I studied, I would pass.", "If I study, I will pass."],
    ),
    "unless": (
        ["We will be late unless we hurry.", "Unless it rains, we eat outside."],
        ["If it rains, we eat inside.", "We will be late until we hurry."],
    ),
    "wish": (
        ["I wish I had more friends.", "She wishes she could fly.", "If only I knew the answer!"],
        ["I wish you a happy birthday.", "I hope I have more friends.", "Only I knew the answer."],
    ),
    "causative": (
        ["I had my hair cut yesterday.", "She got her car repaired."],
        ["I cut my hair yesterday.", "She has repaired her car.", "He has a friend called Tom."],
    ),
    "indirect-question": (
        ["I don't know where he lives.", "She asked if I was hungry.", "Can you tell me what this means?"],
        ["Where does he live?", "I know that he lives here.", "If I was hungry, I ate.", "The house where he lives is old."],
    ),
    "reported-speech": (
        ["She said that the car was red.", "He told me he was tired.", "They promised that they would help."],
        ["She said goodbye.", "I think that the car is red.", "He asked me to wait.", "She asked where I lived."],
    ),
    "time-clause": (
        ["When you heat water, it boils.", "Call me as soon as you arrive.", "I have known her since we were children.",
         "By the time she called, we had left."],
        ["When did you arrive?", "I left after lunch.", "Since it is late, we should go.", "I remember the day when we met."],
    ),
    "reason-clause": (
        ["He stayed home because he was ill.", "Since it is late, we should go."],
        ["He stayed home because of the rain.", "I have known her since we were children.", "He was ill, so he stayed home."],
    ),
    "contrast-clause": (
        ["Although it was cold, we went swimming.", "She smiled even though she was sad."],
        ["It was cold, but we went swimming.", "Because it was cold, we stayed inside.", "I thought about it."],
    ),
    "purpose-clause": (
        ["She went out to buy some milk.", "He works hard in order to succeed.", "Speak up so that we can hear you."],
        ["She wants to buy some milk.", "He was so tired that he fell asleep.", "She is happy to help."],
    ),
    "so-such-that": (
        ["He was so tired that he fell asleep.", "It was such a nice day that we went out."],
        ["He was so tired.", "Speak up so that we can hear you.", "He said that he was tired."],
    ),
    "as-as": (
        ["My brother is as tall as my father.", "I don't have as much money as you."],
        ["My brother is taller than my father.", "Call me as soon as you arrive.", "He works as a driver."],
    ),
    "too-enough": (
        ["This coffee is too hot.", "She is old enough to drive.", "We don't have enough chairs."],
        ["This coffee is very hot.", "I like it too.", "Two men came in."],
    ),
    "make-let": (
        ["The film made me cry.", "Let me carry your bag.", "She helped him find his keys."],
        ["She made a cake.", "The film wanted me to cry.", "Let's go home."],
    ),
    "be-used-to": (
        ["I am used to living alone.", "She got used to the cold weather."],
        ["I used to live alone.", "A pen is used to write.", "She used the car."],
    ),
    "question-tag": (
        ["You are tired, aren't you?", "She doesn't smoke, does she?", "He can swim, can't he?"],
        ["Are you tired?", "Why are you tired?", "You are tired."],
    ),
    "wh-question": (
        ["Where do you live?", "Who called you?", "How old is your sister?", "What are you doing?"],
        ["Do you live here?", "I know where you live.", "When he came, was it late?"],
    ),
    "yes-no-question": (
        ["Do you speak English?", "Is your sister at home?", "Have they finished?"],
        ["Where do you live?", "You are tired, aren't you?", "They have finished."],
    ),
    "imperative": (
        ["Close the door.", "Don't touch that button!", "Please sit down."],
        ["You close the door.", "He wants to close the door.", "Can you close the door?"],
    ),
    "there-is": (
        ["There is a cat in the garden.", "There were many people.", "There has been an accident."],
        ["The cat is there.", "It is a cat.", "We went there."],
    ),
    "quantifier": (
        ["How many books do you have?", "There is a lot of noise.", "I have a few questions.", "Do you have any milk?"],
        ["I like it very much.", "This is much better.", "I have three books."],
    ),
    "reflexive-pronoun": (
        ["She taught herself French.", "Help yourselves!"],
        ["She taught her French.", "She did it on her own."],
    ),
}

POSITIVE = [(rule, s) for rule, (good, _) in CASES.items() for s in good]
NEGATIVE = [(rule, s) for rule, (_, bad) in CASES.items() for s in bad]


def test_every_rule_has_enough_examples():
    assert set(CASES) == set(RULES)
    assert len(RULES) == 53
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
        ("I'd have gone home.", {"modal-verb", "modal-perfect"}),
        ("He's been working.", {"present-perfect-continuous"}),
        ("It's made in Italy.", {"passive"}),
        ("The cake is being made.", {"present-continuous", "passive"}),
        ("She has washed and dried it.", {"present-perfect"}),
        ("He has to be told.", {"present-simple", "have-to", "passive"}),
        ("If they had known, they would be here.", {"past-perfect", "modal-verb", "conditional-mixed"}),
        ("I used to smoke.", {"used-to"}),
        ("They've got to leave.", {"have-to"}),
        ("She has her car washed.", {"present-simple", "causative"}),
        ("You are tired, aren't you?", {"present-simple", "question-tag"}),
        ("You'd better leave.", {"had-better"}),
        ("It was such a long walk that we got tired.", {"past-simple", "so-such-that"}),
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
        ("used-to", "I used to live in Hanoi.", [["used", "to", "live"]]),
        ("time-clause", "Call me as soon as you arrive.", [["as", "soon", "as", "arrive"]]),
        ("question-tag", "You are tired, aren't you?", [["are", "n't", "you"]]),
        ("quantifier", "There is a lot of noise.", [["a", "lot", "of"]]),
        ("reported-speech", "She said that the car was red.", [["said", "that", "was"]]),
        ("so-such-that", "He was so tired that he fell asleep.", [["so", "tired", "that"]]),
        ("past-simple", "He opened the door and closed the window.", [["opened"], ["closed"]]),
    ],
)
def test_highlighted_words(matched_words, rule, sentence, expected):
    assert matched_words(sentence, rule) == expected
