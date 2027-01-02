"""Builds the German Wiktionary files in src/main/resources/phrases (US-19). Only needed to update them.

curl -s --compressed https://kaikki.org/dictionary/German/pos-verb/kaikki.org-dictionary-German-by-pos-verb.jsonl \
  | python build_german_phrases.py ../../langrot-analyzer/app/german/verbs.txt ../src/main/resources/phrases
"""

import json
import re
import sys
from pathlib import Path

from build_phrases import MAX_EXAMPLE, SKIPPED_TAGS, clean, usable

SKIPPED = SKIPPED_TAGS | set(
    "Austria Bavaria Switzerland Southern-Germany Northern-Germany Central-Germany proscribed literary no-longer-productive".split()
)
ODD_DEFINITION = re.compile(
    r"non-idiomatic|Alternative|synonym of|^used |erection|urinat|\bpee\b|\bdefecat|\bkill|\bdie\b|drunk|drug|murder|vomit|"
    r"castrat|sexual|\bgun\b|cocaine|hit on|\bwar\b|corpse",
    re.IGNORECASE,
)
# Colloquial short forms, verbs that are rarely separated, and verbs for bodily functions.
SKIPPED_VERBS = set(
    "abkacken abkratzen absaufen abspritzen abtöten abschmieren ankotzen angrillen anbeißen antrinken aufgeilen ausknocken "
    "abficken reinpiksen reinfeiern reinspucken rumbringen rumpfuschen umnieten unterdüppen zupflastern wegsterben einbegreifen "
    "auswellen ausrinnen abrinnen durchrinnen beigehen beiziehen auftunken auflodern schwertun breittreten ablutschen "
    "daherschwimmen emporschnellen hinwegtrösten durchrasseln volllaufen zuzwicken abschminken ausfressen aufbellen "
    "aufbraten abbleiben ausleben durchbluten überschäumen übergießen überhelfen unterstehen überwiegen herunterstufen".split()
)
# Sayings about everyday things. Most other idioms of Wiktionary are too rare to be worth learning first.
COLLOCATIONS = set(
    "über die Runden kommen|in die Luft sprengen|auf die Nerven gehen|sich den Kopf zerbrechen|laufen lassen|sitzen bleiben|"
    "zur Verfügung stellen|einen Vogel haben|infrage kommen|in den Sternen stehen|zum Ausdruck kommen|Gas geben|Spaß machen|"
    "Bescheid sagen|ins Wasser fallen|Sinn ergeben|Schluss machen|in Beschlag nehmen|in Kauf nehmen|aus allen Wolken fallen|"
    "auf den Arm nehmen|sich aus dem Staub machen|einen Blick werfen|auf der Hand liegen|aus dem Ruder laufen|"
    "an der Tagesordnung sein|den Braten riechen|ins Auge gehen|zu schätzen wissen|einen Besuch abstatten|in die Enge treiben|"
    "auf den Schlips treten|Rechnung tragen|aus der Not eine Tugend machen|das Jawort geben|unter einen Hut bringen|"
    "abwarten und Tee trinken|am Ball bleiben|das Licht der Welt erblicken|sich Mühe geben|Trübsal blasen|"
    "auf einen Nenner bringen|den Finger in die Wunde legen|auf dem Laufenden halten|sich einen Kopf machen|im Kopf haben|"
    "Ernst machen|dem Frieden nicht trauen|auf einem anderen Blatt stehen|zu tun haben|zum Vorschein kommen|im Weg stehen|"
    "in die Luft fliegen|Daumen drücken|Däumchen drehen|aus dem Ärmel schütteln|Hoffnungen machen|erkältet sein|"
    "ein Hühnchen rupfen|nicht alle Tassen im Schrank haben|den Teufel an die Wand malen|durch den Kakao ziehen|"
    "auf der Nase herumtanzen|zur Schau tragen|Ruhe geben|in Grenzen halten|lieb haben|an den Tag legen".split("|")
)
MAX_MEANINGS = 4
HEADER = (
    "# From Wiktionary (https://en.wiktionary.org), CC BY-SA 4.0, shortened. Read with wiktextract (https://kaikki.org).\n"
    "# Made by tools/build_german_phrases.py. One meaning per line: phrase | definition | example\n"
)


def definition_of(glosses):
    """'To keep: a plan', where the last part alone would say too little."""
    last = clean(glosses[-1])
    if len(glosses) > 1 and not last.startswith("to "):
        last = clean(glosses[-2]).rstrip(":.") + ": " + last
    return last[0].upper() + last[1:]


def meanings(entry, has_phrase):
    for sense in entry["senses"]:
        if not sense.get("glosses") or SKIPPED & set(sense.get("tags", [])) or "form_of" in sense:
            continue
        definition = definition_of(sense["glosses"])
        examples = [
            clean(example["text"])
            for example in sense.get("examples", [])
            if example.get("text") and "ref" not in example and example.get("type") != "quotation"
        ]
        examples = [e for e in examples if 10 <= len(e) <= MAX_EXAMPLE and e[0].isupper() and e[-1] in ".!?" and usable(e)]
        examples = [e for e in examples if has_phrase(e)]
        if examples and len(definition) <= 200 and usable(definition) and not ODD_DEFINITION.search(definition):
            yield definition, examples[0]


def has_separable_verb(particle, verb):
    """'Ich rufe dich an' or 'angerufen'. Vowels may change, so only the first letters of the verb must fit."""
    start = re.match(r"[^aeiouäöüy]*", verb).group() or verb[0]
    start = {"g": "g", "s": "s"}.get(start, start)
    joined = re.compile(rf"\b{particle}(zu|ge)?{start}", re.IGNORECASE)
    apart = re.compile(rf"\b{start}\w*\b.*\b{particle}\b", re.IGNORECASE)
    irregular = {"gehen": "ging", "stehen": "stand", "sein": "war"}.get(verb)
    return lambda text: bool(
        joined.search(text) or apart.search(text) or irregular and re.search(rf"\b{irregular}\w*\b.*\b{particle}\b", text)
    )


def separable_verbs(path):
    """The verbs of the analyzer, which marks the particle with a plus. 'übersetzen' is left out, because it has both forms."""
    verbs = [line.split("|")[0] for line in Path(path).read_text(encoding="utf-8").splitlines() if "|" in line]
    joined = {verb for verb in verbs if "+" not in verb}
    return {v.replace("+", ""): v.split("+") for v in verbs if "+" in v and v.replace("+", "") not in joined}


def main(verbs, target):
    separable = separable_verbs(verbs)
    found = {"separable-verbs-wiktionary": {}, "german-collocations-wiktionary": {}}
    for line in sys.stdin.buffer:
        entry = json.loads(line)
        word = entry["word"]
        if word in COLLOCATIONS:
            found["german-collocations-wiktionary"].setdefault(word, []).extend(meanings(entry, lambda text: True))
        elif word in separable and word not in SKIPPED_VERBS:
            particle, verb = separable[word]
            found["separable-verbs-wiktionary"].setdefault(word, []).extend(
                meanings(entry, has_separable_verb(particle, verb))
            )
    for name, phrases in found.items():
        lines = [
            f"{phrase} | {definition} | {example}\n"
            for phrase, senses in sorted(phrases.items())
            for definition, example in senses[:MAX_MEANINGS]
        ]
        Path(target, name + ".txt").write_text(HEADER + "".join(lines), encoding="utf-8", newline="\n")
        print(name, sum(bool(s) for s in phrases.values()), "phrases,", len(lines), "meanings")


if __name__ == "__main__":
    main(*sys.argv[1:])
