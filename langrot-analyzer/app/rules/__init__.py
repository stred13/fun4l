"""All English grammar rules of docs/SPEC.md, section 6. The German ones are in app/german/rules.

To add a rule, write a detector with @rule in one of these modules.
"""

# The import order is the order of the rules in a response.
from app.rules import tenses  # noqa: F401  isort: skip
from app.rules import modals_and_passive  # noqa: F401  isort: skip
from app.rules import conditionals  # noqa: F401  isort: skip
from app.rules import structures  # noqa: F401  isort: skip
from app.rules import phrasal_verbs  # noqa: F401  isort: skip
from app.rules import semi_modals  # noqa: F401  isort: skip
from app.rules import clauses  # noqa: F401  isort: skip
from app.rules import sentence_types  # noqa: F401  isort: skip
from app.rules.registry import RULES, detect

__all__ = ["RULES", "detect"]
