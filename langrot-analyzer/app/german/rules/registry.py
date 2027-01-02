"""The list of German detectors."""

from app.rules.registry import Registry

_GERMAN = Registry()
RULES = _GERMAN.rules
detect = _GERMAN.detect


def rule(name: str):
    """Register a detector. All German ids start with 'de-'."""
    return _GERMAN.rule(f"de-{name}")
