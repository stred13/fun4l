"""The list of detectors of one language."""

from collections.abc import Callable, Iterable

from spacy.tokens import Span, Token

Match = Iterable[Token]
Detector = Callable[[Span], Iterable[Match]]


class Registry:
    def __init__(self) -> None:
        self.rules: dict[str, Detector] = {}

    def rule(self, rule_id: str) -> Callable[[Detector], Detector]:
        """Register a function that yields the matching words of each match."""

        def register(detector: Detector) -> Detector:
            if rule_id in self.rules:
                raise ValueError(f"Rule {rule_id} is registered twice")
            self.rules[rule_id] = detector
            return detector

        return register

    def detect(self, sent: Span) -> list[tuple[str, list[list[Token]]]]:
        """Return every rule found in the sentence, with its matches in word order."""
        found = []
        for rule_id, detector in self.rules.items():
            matches = {tuple(sorted(set(match), key=lambda t: t.i)) for match in detector(sent)}
            if matches:
                ordered = sorted(matches, key=lambda match: [t.i for t in match])
                found.append((rule_id, [list(match) for match in ordered]))
        return found


_ENGLISH = Registry()
RULES = _ENGLISH.rules
rule = _ENGLISH.rule
detect = _ENGLISH.detect
