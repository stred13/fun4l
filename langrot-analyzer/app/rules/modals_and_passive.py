"""Modal verbs and the passive."""

from app.rules.registry import rule
from app.rules.verbs import is_will, verb_groups


@rule("modal-verb")
def modal_verb(sent):
    in_group = set()
    for group in verb_groups(sent):
        in_group.update(group.auxiliaries)
        if group.has_modal:
            yield group.tokens
    # A modal can stand alone, as in 'Yes, I can.'
    for token in sent:
        if token.tag_ == "MD" and not is_will(token) and token not in in_group:
            yield [token]


@rule("passive")
def passive(sent):
    for group in verb_groups(sent):
        helpers = [t for t in group.auxiliaries if t.dep_ == "auxpass"]
        # "He's eaten sushi" and "He's been working" can look passive to the model.
        is_active = group.shape == "have:present participle" or not group.shape.endswith(("participle", "to"))
        if helpers and not is_active:
            yield [*helpers, group.head]
