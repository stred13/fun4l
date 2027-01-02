"""All German grammar rules of docs/SPEC.md, section 6.

To add a rule, write a detector with @rule in one of these modules.
"""

# The import order is the order of the rules in a response.
from app.german.rules import verb_forms  # noqa: F401  isort: skip
from app.german.rules import conditionals  # noqa: F401  isort: skip
from app.german.rules import clauses  # noqa: F401  isort: skip
from app.german.rules import word_order  # noqa: F401  isort: skip
from app.german.rules import comparison  # noqa: F401  isort: skip
from app.german.rules import cases  # noqa: F401  isort: skip
from app.german.rules import verb_patterns  # noqa: F401  isort: skip
from app.german.rules import sentence_types  # noqa: F401  isort: skip
from app.german.rules import nouns  # noqa: F401  isort: skip
from app.german.rules.registry import RULES, detect

__all__ = ["RULES", "detect"]
