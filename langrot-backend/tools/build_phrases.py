"""Builds the Wiktionary files in src/main/resources/phrases (US-15). Only needed to update them.

curl -s --compressed https://kaikki.org/dictionary/English/pos-verb/kaikki.org-dictionary-English-by-pos-verb.jsonl \
  | python build_phrases.py ../src/main/resources/phrases
"""

import json
import re
import sys
from pathlib import Path

PARTICLES = set(
    "aback about above across after against ahead along apart around aside at away back behind between by down for "
    "forth forward from in into of off on onto out over past round through to together under up upon with without".split()
)
# Labels of meanings that do not help a learner of everyday English.
SKIPPED_TAGS = set(
    "abbreviation alt-of archaic dated dialectal derogatory ethnic form-of historical misspelling nonstandard obsolete "
    "offensive poetic rare slur vulgar euphemistic uncommon Scotland Ireland Nigeria India Singapore Geordie regional "
    "Internet Northern-England slang".split()
)
SKIPPED_WORDS = re.compile(
    r"\b(fuck\w*|shit\w*|ass|arse|bitch\w*|sex\w*|penis|vagina|masturbat\w*|orgasm\w*|ejaculat\w*|erection|prostitut\w*|"
    r"incest|cock|cunt|dick|piss\w*|rape\w*|whore\w*|nigg\w*|naked|suicide|breasts?|semen|genital\w*|aroused?)\b",
    re.IGNORECASE,
)
# Too literal to be worth learning as a phrase, or odd for a learner. Every "go to" in a text would be a match.
SKIPPED_PHRASES = set(
    "go to|come to|get to|go in|come in|go into|go from|come from|go with|come with|go for|go at|do for|do with|do to|"
    "have to|use to|do by|bring to|have on|have at|have in|do in|do on|make of|call to|come for|come at|put to|"
    "have got|have a cow|have truck with|hold one's water|make one's bow|get one's groove on|go to the mat|pick one's nose|"
    "take for a spin|take a gander|turn in one's grave|put paid to|get someone's goat".split("|")
)
MAX_MEANINGS = 4
MAX_EXAMPLE = 140
HEADER = (
    "# From Wiktionary (https://en.wiktionary.org), CC BY-SA 4.0, shortened. Read with wiktextract (https://kaikki.org).\n"
    "# Made by tools/build_phrases.py. One meaning per line: phrase | definition | example\n"
)
# The first letters are enough to see that an example has the verb: bring, brought.
IRREGULAR = {
    "be": "is|are|was|were|am|been|being|be", "go": "went|go|gone|goes|going", "buy": "bought|buy", "bring": "br",
    "think": "th", "catch": "ca", "teach": "ta|te", "seek": "se|so", "eat": "ate|eat", "wear": "w", "have": "ha|'ve|'d|'s",
}


def names(categories):
    return {c if isinstance(c, str) else c.get("name", "") for c in categories}


def kind_of(entry, categories):
    words = entry["word"].split()
    if any(name.startswith("English phrasal verbs") for name in categories):
        return "phrasal-verbs" if 2 <= len(words) <= 3 and all(w in PARTICLES for w in words[1:]) else None
    if "English light verb constructions" in categories:
        return "collocations-wiktionary" if 2 <= len(words) <= 6 else None
    return None


def has_phrase(text, phrase):
    """The example must use the words of the phrase, the first one in any form."""
    first, *rest = [w for w in re.findall(r"[\w'-]+", phrase.lower()) if w not in {"a", "an", "the"}]
    start = IRREGULAR.get(first, re.escape(first[: 1 if len(first) < 4 else 2]))
    words = re.findall(r"[\w'’-]+", text.lower())
    rest = [w for w in rest if w not in {"someone", "something", "one", "one's", "someone's", "oneself", "one’s", "their"}]
    for i, word in enumerate(words):
        if re.match(rf"({start})", word) and all(w in words[i + 1 : i + 10] for w in rest):
            return True
    return False


def clean(text):
    return re.sub(r"\s+", " ", text).strip()


def usable(text):
    return "|" not in text and "other than figuratively" not in text and not SKIPPED_WORDS.search(text)


def meanings(entry):
    for sense in entry["senses"]:
        if not sense.get("glosses") or SKIPPED_TAGS & set(sense.get("tags", [])) or "form_of" in sense:
            continue
        definition = clean(sense["glosses"][-1])
        examples = [
            clean(e["text"])
            for e in sense.get("examples", [])
            if e.get("text") and "ref" not in e and e.get("type") != "quotation"
        ]
        examples = [
            e for e in examples
            if 15 <= len(e) <= MAX_EXAMPLE and e[0].isupper() and e[-1] in ".!?" and has_phrase(e, entry["word"]) and usable(e)
        ]
        if examples and len(definition) <= 200 and usable(definition):
            yield definition, examples[0]


def main(target):
    found = {"phrasal-verbs": {}, "collocations-wiktionary": {}}
    for line in sys.stdin:
        if "phrasal verbs formed" not in line and "light verb constructions" not in line:
            continue
        entry = json.loads(line)
        categories = names(entry.get("categories", [])).union(*(names(s.get("categories", [])) for s in entry["senses"]))
        kind = kind_of(entry, categories)
        skipped = entry["word"] in SKIPPED_PHRASES or entry["word"].startswith("be ")
        if kind and not skipped and usable(entry["word"]):
            found[kind].setdefault(entry["word"], []).extend(meanings(entry))
    for kind, phrases in found.items():
        lines = [
            f"{phrase} | {definition} | {example}\n"
            for phrase, senses in sorted(phrases.items())
            for definition, example in senses[:MAX_MEANINGS]
        ]
        Path(target, kind + ".txt").write_text(HEADER + "".join(lines), encoding="utf-8", newline="\n")
        print(kind, sum(bool(s) for s in phrases.values()), "phrases,", len(lines), "meanings")


if __name__ == "__main__":
    main(sys.argv[1])
