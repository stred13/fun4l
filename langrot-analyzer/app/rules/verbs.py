"""Verb groups: a main verb with its auxiliaries, such as 'has been waiting'."""

from collections.abc import Iterator
from dataclasses import dataclass

from spacy.tokens import Span, Token

from app.model import irregular_base

_AUX_DEPS = {"aux", "auxpass"}
_SUBJECT_DEPS = {"nsubj", "nsubjpass", "csubj", "csubjpass", "expl"}
_BE = {"be", "am", "is", "are", "was", "were", "been", "being", "'m", "'re"}
_HAVE = {"have", "has", "had", "having", "'ve"}
_WILL = {"will", "'ll", "wo"}


def lower(token: Token) -> str:
    return token.lower_


def is_verb(token: Token) -> bool:
    return token.tag_.startswith("VB")


def is_will(token: Token) -> bool:
    return token.tag_ == "MD" and lower(token) in _WILL


@dataclass(frozen=True)
class VerbGroup:
    head: Token
    auxiliaries: tuple[Token, ...]  # in word order, without 'to'
    is_infinitive: bool  # has 'to'

    @property
    def tokens(self) -> tuple[Token, ...]:
        return (*self.auxiliaries, self.head)

    @property
    def shape(self) -> str:
        """The form of the group as text, with one part per word.

        Examples: 'present' (lives), 'do:past base' (did call),
        'have:present been ing' (has been waiting), 'would have participle'.
        """
        if self.is_infinitive:
            return "to"
        return " ".join([*self.auxiliary_shapes, self._main()])

    @property
    def auxiliary_shapes(self) -> list[str]:
        return [self._auxiliary(i) for i in range(len(self.auxiliaries))]

    @property
    def has_modal(self) -> bool:
        """True for a modal verb other than 'will'. "I'd gone" has none: 'd is 'had'."""
        return any(
            token.tag_ == "MD" and shape not in {"will", "have:past"}
            for token, shape in zip(self.auxiliaries, self.auxiliary_shapes, strict=True)
        )

    @property
    def is_present(self) -> bool:
        return self._starts_with("present")

    @property
    def is_past(self) -> bool:
        return self._starts_with("past")

    def _starts_with(self, tense: str) -> bool:
        return self.shape.split()[0].split(":")[-1] == tense

    def _auxiliary(self, i: int) -> str:
        token = self.auxiliaries[i]
        word = lower(token)
        if is_will(token):
            return "will"
        if word == "'d":
            # The next word decides: "I'd go", "I'd have gone", but "I'd gone".
            following = self.tokens[i + 1]
            return "have:past" if following.tag_ in {"VBN", "VBD"} else "would"
        if token.tag_ == "MD":
            return word
        if i > 0:
            return {"been": "been", "being": "being"}.get(word, "have" if word in _HAVE else word)
        if word == "'s":
            return "have:present" if self._s_means_has() else "be:present"
        verb = "be" if word in _BE else "have" if word in _HAVE else token.lemma_
        return f"{verb}:{_tense(token)}"

    def _s_means_has(self) -> bool:
        """Tell "He's eaten" from "He's eating" and "It's made here"."""
        if self.head.tag_ == "VBG":
            return len(self.auxiliaries) > 1 and lower(self.auxiliaries[1]) == "been"
        if len(self.auxiliaries) > 1:
            return lower(self.auxiliaries[1]) == "been"
        children = {child.dep_ for child in self.head.children}
        # A passive verb has no object of its own.
        return "auxpass" not in children or ("dobj" in children and "agent" not in children)

    def _main(self) -> str:
        if self.head.tag_ == "VBG":
            return "ing"
        if not self.auxiliaries:
            return _tense(self.head)
        # After an auxiliary the model sometimes says VBD for a participle.
        return "participle" if self.head.tag_ in {"VBN", "VBD"} else "base"


def _tense(token: Token) -> str:
    if token.tag_ == "VBD":
        return "past"
    if token.tag_ == "VBP":
        # 'forgot' is sometimes tagged as present, but its form is past.
        is_past = token.lemma_ != "be" and lower(token) not in _BE | _HAVE and irregular_base(token.text)
        return "past" if is_past else "present"
    if token.tag_ == "VBZ":
        return "present"
    if token.tag_ == "VBN":
        has_subject = any(child.dep_ == "nsubj" for child in token.children)
        return "past" if has_subject else "participle"
    return "base"


def verb_group(head: Token) -> VerbGroup:
    helpers = _helpers(head)
    if not helpers and head.dep_ == "conj" and _shares_auxiliaries(head):
        helpers = _helpers(head.head)
    return VerbGroup(
        head=head,
        auxiliaries=tuple(t for t in helpers if t.tag_ != "TO"),
        is_infinitive=any(t.tag_ == "TO" for t in helpers),
    )


def _helpers(head: Token) -> list[Token]:
    return [t for t in head.children if t.dep_ in _AUX_DEPS]


def _shares_auxiliaries(head: Token) -> bool:
    """In 'She has washed and dried it', 'dried' also belongs to 'has'."""
    if any(child.dep_ in _SUBJECT_DEPS for child in head.children):
        return False
    first = head.head
    if first.tag_ == "VBN" and head.tag_ == "VBD":
        # Regular participles look like the past, so the model can mix them up.
        return any(lower(t) in _HAVE for t in _helpers(first))
    return head.tag_ == first.tag_ and first.tag_ in {"VB", "VBN", "VBG"}


def verb_groups(sent: Span) -> Iterator[VerbGroup]:
    for token in sent:
        if is_verb(token) and token.dep_ not in _AUX_DEPS:
            yield verb_group(token)


def going_to_infinitive(verb: Token) -> Token | None:
    """For 'going' in 'is going to visit', return 'visit'."""
    if lower(verb) not in {"going", "gon"} or not verb_group(verb).auxiliaries:
        return None
    for child in verb.children:
        if child.dep_ == "xcomp" and child.tag_ == "VB" and to_of(child) is not None:
            return child
    return None


def to_of(infinitive: Token) -> Token | None:
    return next((t for t in infinitive.children if t.dep_ == "aux" and t.tag_ == "TO"), None)
