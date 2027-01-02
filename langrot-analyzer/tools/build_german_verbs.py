"""Builds app/german/verbs.txt from Wiktionary. Only needed to update it.

curl -s --compressed https://kaikki.org/dictionary/German/pos-verb/kaikki.org-dictionary-German-by-pos-verb.jsonl \
  | python build_german_verbs.py ../app/german/verbs.txt
"""

import json
import re
import sys
from pathlib import Path

HEADER = (
    "# From Wiktionary (https://en.wiktionary.org), CC BY-SA 4.0. Read with wiktextract (https://kaikki.org).\n"
    "# Made by tools/build_german_verbs.py.\n"
    "# verb|helper verbs of the Perfekt|present|present subjunctive|past|past subjunctive|past participle|imperative\n"
    "# A separable verb has only its name, with a + after the particle, and its helper verbs.\n"
)
SKIPPED_TAGS = {"archaic", "obsolete", "rare", "dialectal", "misspelling", "alt-of", "form-of", "nonstandard", "Old"}
WORD = re.compile(r"[a-zäöüß]+")
COLUMNS = [
    {"indicative", "present"}, {"subjunctive-i"}, {"indicative", "preterite"}, {"subjunctive-ii"},
    {"participle", "past"}, {"imperative"},
]


def line_of(entry):
    verb = entry["word"]
    senses = entry.get("senses", [])
    if not WORD.fullmatch(verb) or all(SKIPPED_TAGS & set(sense.get("tags", [])) for sense in senses):
        return None
    forms = [(form["form"], set(form.get("tags", []))) for form in entry.get("forms", [])]
    helpers = " ".join(sorted({form for form, tags in forms if "auxiliary" in tags and form in {"haben", "sein"}}))
    particles = {
        form.split()[1]
        for form, tags in forms
        if {"indicative", "present", "first-person", "singular"} <= tags and len(form.split()) == 2
    }
    if len(particles) == 1 and verb.startswith(particle := particles.pop()):
        return f"{particle}+{verb.removeprefix(particle)}|{helpers}"
    columns = [
        sorted({form for form, tags in forms if wanted <= tags and WORD.fullmatch(form)}) for wanted in COLUMNS
    ]
    if not columns[0] or not columns[4]:
        return None
    return "|".join([verb, helpers, *(" ".join(column) for column in columns)])


def main():
    lines = set()
    for raw in sys.stdin.buffer:
        entry = json.loads(raw)
        if entry.get("lang_code") == "de" and (line := line_of(entry)):
            lines.add(line)
    Path(sys.argv[1]).write_text(HEADER + "\n".join(sorted(lines)) + "\n", encoding="utf-8", newline="\n")
    print(len(lines), "verbs")


if __name__ == "__main__":
    main()
