"""Adjective endings and negation."""

from app.german.rules.registry import rule


@rule("adjective-ending")
def adjective_ending(sent):
    for token in sent:
        if token.tag_ == "ADJA" and token.head.pos_ in {"NOUN", "PROPN"} and token.i < token.head.i and not token.text[0].isdigit():
            yield [token, token.head]


@rule("negation")
def negation(sent):
    for token in sent:
        if token.lower_ == "nicht":
            # 'nicht nur ... sondern auch' says that both are true.
            if token.i + 1 == sent.end or token.nbor(1).lower_ != "nur":
                yield [token]
        elif token.tag_ == "PIAT" and token.lower_.startswith("kein"):
            yield [token, token.head]
