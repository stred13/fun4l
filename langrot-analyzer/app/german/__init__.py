"""The German part of the analyzer: model, corrections, verb forms and grammar rules."""

from app.german.model import nlp
from app.german.rules import RULES, detect

__all__ = ["RULES", "detect", "nlp"]
