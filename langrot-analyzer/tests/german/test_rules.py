"""New German sentences for each rule: some must match it, similar ones must not. The prefix 'de-' is left out."""

import pytest

from app.german import RULES

# rule: (sentences that must match, similar sentences that must not)
CASES = {
    "praesens": (
        ["Meine Schwester arbeitet in einer Bank.", "Du kommst immer zu spät.", "Ich kann Deutsch."],
        ["Meine Schwester arbeitete in einer Bank.", "Ich kann gut schwimmen.", "Wir haben lange geschlafen."],
    ),
    "present-since": (
        ["Seit einem Monat lernt er Spanisch.", "Wir kennen uns seit der Schule."],
        ["Er lernt Spanisch.", "Er hat seit gestern nichts gegessen.", "Seit er hier wohnt, ist er glücklich."],
    ),
    "perfekt": (
        ["Wir haben lange geschlafen.", "Der Zug ist pünktlich angekommen.", "Hast du das gewusst?",
         "Sie hat gestern arbeiten müssen.", "Tom hat einen Brief bekommen.", "Habt ihr Tom kontaktiert?",
         "Er hat mich reingelegt."],
        ["Wir hatten lange geschlafen.", "Wir haben ein Haus.", "Das Fenster ist geöffnet."],
    ),
    "praeteritum": (
        ["Der Hund schlief im Garten.", "Wir waren gestern müde.", "Sie hatte einen alten Koffer."],
        ["Der Hund schläft im Garten.", "Wir waren gestern angekommen.", "Der Brief wurde geschrieben."],
    ),
    "plusquamperfekt": (
        ["Sie hatte den Schlüssel vergessen.", "Der Bus war schon abgefahren."],
        ["Sie hat den Schlüssel vergessen.", "Sie hatte keinen Schlüssel.", "Sie hätte den Schlüssel vergessen."],
    ),
    "futur-1": (
        ["Es wird bald regnen.", "Wir werden dir helfen."],
        ["Er wird Lehrer.", "Das Haus wird verkauft.", "Ich würde dir helfen."],
    ),
    "futur-2": (
        ["Bis morgen wird er die Arbeit beendet haben."],
        ["Morgen wird er die Arbeit beenden.", "Er hat die Arbeit beendet."],
    ),
    "modal-verb": (
        ["Kannst du schwimmen?", "Sie musste lange warten.", "Ich möchte einen Kaffee trinken.",
         "Das Auto muss repariert werden."],
        ["Ich kann Deutsch.", "Ich mag Kaffee.", "Sie wartet lange."],
    ),
    "brauchen-zu": (
        ["Du brauchst heute nicht zu kommen.", "Ihr braucht keine Angst zu haben."],
        ["Du brauchst keine Hilfe.", "Du musst heute nicht kommen.", "Er versucht, nicht zu lachen."],
    ),
    "lassen": (
        ["Ich lasse mein Auto reparieren.", "Sie lässt ihre Kinder spielen."],
        ["Ich lasse den Schlüssel hier.", "Ich repariere mein Auto.", "Sie will ihre Kinder sehen."],
    ),
    "konjunktiv-2": (
        ["Ich hätte gern einen Kaffee.", "Könntest du mir helfen?", "Das wäre schön.", "Ich würde gern kommen."],
        ["Ich hatte einen Kaffee.", "Ich wäre gern gekommen.", "Ich möchte einen Kaffee."],
    ),
    "konjunktiv-2-past": (
        ["Ich wäre gern gekommen.", "Du hättest anrufen können.", "Das hätte ich nie gedacht."],
        ["Ich würde gern kommen.", "Ich war schon gekommen.", "Ich hätte gern ein Eis."],
    ),
    "konjunktiv-1": (
        ["Sie sagt, sie sei krank.", "Er behauptet, er könne fliegen.", "Der Minister sagte, er wisse nichts."],
        ["Sie sagt, sie ist krank.", "Ich habe Hunger.", "Sie sagen, sie haben Hunger."],
    ),
    "conditional-real": (
        ["Wenn du Zeit hast, gehen wir ins Kino.", "Ich komme, falls ich kann."],
        ["Wenn du Zeit hättest, würden wir ins Kino gehen.", "Als du Zeit hattest, gingen wir ins Kino.",
         "Weil du Zeit hast, gehen wir ins Kino."],
    ),
    "conditional-unreal": (
        ["Wenn ich reich wäre, würde ich viel reisen.", "Er würde die Prüfung bestehen, wenn er mehr lernte."],
        ["Wenn ich reich bin, reise ich viel.", "Wenn ich reich gewesen wäre, wäre ich viel gereist.",
         "Ich würde gern reisen."],
    ),
    "conditional-unreal-past": (
        ["Wenn du angerufen hättest, hätte ich dir geholfen."],
        ["Wenn du anrufen würdest, würde ich dir helfen.", "Ich hätte dir gern geholfen.",
         "Wenn du anrufst, helfe ich dir."],
    ),
    "wish": (
        ["Ich wünschte, du wärst hier.", "Wenn ich doch mehr Zeit hätte!"],
        ["Ich wünsche dir viel Glück.", "Er wünschte uns eine gute Reise.",
         "Wenn ich Zeit hätte, würde ich kommen."],
    ),
    "passiv": (
        ["Hier wird Deutsch gesprochen.", "Der Brief muss heute geschrieben werden.",
         "Die Brücke ist 1950 gebaut worden."],
        ["Er wird Arzt.", "Er wird kommen.", "Die Tür ist geschlossen."],
    ),
    "zustandspassiv": (
        ["Das Fenster ist geöffnet.", "Der Tisch war schon gedeckt."],
        ["Das Fenster wird geöffnet.", "Der Zug ist angekommen.", "Das Fenster ist groß."],
    ),
    "man": (
        ["Hier darf man nicht parken.", "Man lernt nie aus."],
        ["Der Mann darf hier nicht parken.", "Hier darf niemand parken."],
    ),
    "relativsatz": (
        ["Die Frau, die dort steht, ist meine Lehrerin.", "Das ist der Film, den ich gesehen habe.",
         "Die Stadt, in der ich wohne, ist klein.",
         "Das Geschäft, in dem Sie Brot einkaufen, ist neu."],
        ["Die Frau steht dort.", "Ich weiß, dass die Frau dort steht.", "Den habe ich gesehen.",
         "Weißt du, wo mein Schlüssel ist?"],
    ),
    "dass-clause": (
        ["Ich glaube, dass er recht hat.", "Es freut mich, dass du da bist."],
        ["Ich glaube, er hat recht.", "Das glaube ich nicht.", "Ich frage mich, ob er recht hat."],
    ),
    "indirect-question": (
        ["Weißt du, wo mein Schlüssel ist?", "Er fragt, ob du kommst.", "Ich weiß nicht, warum sie weint."],
        ["Wo ist mein Schlüssel?", "Ich weiß, dass du kommst.", "Warum weint sie?", "Ich tue das, was er sagt."],
    ),
    "time-clause": (
        ["Nachdem er gegessen hatte, schlief er ein.", "Ruf mich an, sobald du zu Hause bist.",
         "Bevor wir gehen, trinken wir einen Tee."],
        ["Mein Bruder ist älter als ich.", "Während des Essens schlief er ein.", "Seit gestern regnet es."],
    ),
    "reason-clause": (
        ["Sie bleibt im Bett, weil sie krank ist.", "Da es spät war, nahmen wir ein Taxi."],
        ["Sie bleibt im Bett, denn sie ist krank.", "Da steht ein Taxi.", "Sie ist krank, deshalb bleibt sie im Bett."],
    ),
    "contrast-clause": (
        ["Er ging zur Arbeit, obwohl er krank war."],
        ["Er war krank, aber er ging zur Arbeit.", "Er ging nicht zur Arbeit, weil er krank war."],
    ),
    "purpose-clause": (
        ["Ich spreche laut, damit mich alle hören.", "Er steht früh auf, um den Zug zu erreichen.",
         "Sie kam, um ihre Mutter abzuholen."],
        ["Ich bin damit zufrieden.", "Er versucht, den Zug zu erreichen.", "Er steht um sechs Uhr auf."],
    ),
    "inversion": (
        ["Heute arbeite ich nicht.", "Leider war das Restaurant geschlossen."],
        ["Ich arbeite heute nicht.", "Arbeitest du heute?", "Wann arbeitest du?", "Ich bin müde und gehe ins Bett."],
    ),
    "connector-adverb": (
        ["Es regnet, trotzdem gehen wir spazieren.", "Er war krank. Deshalb blieb er zu Hause."],
        ["Es regnet, aber wir gehen spazieren.", "Obwohl es regnet, gehen wir spazieren.",
         "Was machen wir dann?"],
    ),
    "paired-conjunction": (
        ["Sie spricht nicht nur Deutsch, sondern auch Polnisch.", "Wir fahren entweder heute oder morgen.",
         "Er trinkt weder Kaffee noch Tee."],
        ["Sie spricht nicht Deutsch, sondern Polnisch.", "Wir fahren heute oder morgen.", "Er trinkt noch Tee."],
    ),
    "komparativ": (
        ["Mein Koffer ist schwerer als deiner.", "Ich brauche eine größere Wohnung.", "Sie verdient mehr als er."],
        ["Mein Koffer ist schwer.", "Mein Koffer ist am schwersten.", "Ich wohne nicht mehr hier.",
         "Hast du weitere Fragen?"],
    ),
    "superlativ": (
        ["Das ist der höchste Berg der Welt.", "Sie läuft am schnellsten.",
         "Die Sonne ist das hellste Objekt am Himmel."],
        ["Dieser Berg ist höher.", "Dieser Berg ist hoch.", "Wir sitzen am Fenster.",
         "Das ist mein erster Tag.", "Er hat einen festen Plan."],
    ),
    "so-wie": (
        ["Er ist genauso groß wie sein Bruder.", "Ich laufe so schnell wie du."],
        ["Er ist größer als sein Bruder.", "Er ist so groß.", "Wie groß ist er?"],
    ),
    "je-desto": (
        ["Je älter er wird, desto ruhiger wird er.", "Je länger ich warte, umso müder werde ich."],
        ["Er wird älter und ruhiger.", "Hast du je gewartet?"],
    ),
    "dative-object": (
        ["Ich helfe meiner Mutter.", "Das Buch gehört mir.", "Diese Landschaft gefällt mir.",
         "Sie gibt dem Kind einen Apfel."],
        ["Ich sehe meine Mutter.", "Ich komme mit meiner Mutter.", "Ich wasche mir die Hände.", "Seid ihr müde?"],
    ),
    "genitive": (
        ["Die Farbe des Autos gefällt mir.", "Am Ende der Straße ist ein Park."],
        ["Die Farbe von dem Auto gefällt mir.", "Annas Auto ist rot.", "Die Farbe ist schön."],
    ),
    "accusative-preposition": (
        ["Das Geschenk ist für meinen Vater.", "Wir laufen durch den Wald.", "Er kommt ohne seine Frau."],
        ["Wir laufen mit dem Hund.", "Wir treffen uns um acht Uhr.", "Er interessiert sich für die Kunst.",
         "Was für ein schöner Tag!"],
    ),
    "dative-preposition": (
        ["Ich fahre mit dem Bus.", "Nach dem Essen schlafe ich.", "Sie geht zum Arzt."],
        ["Ich fahre nach Hause.", "Ich warte auf den Bus.", "Er kommt ohne den Hund."],
    ),
    "two-way-preposition": (
        ["Das Buch liegt auf dem Tisch.", "Wir gehen ins Kino.", "Er stellt sich neben mich."],
        ["Ich warte auf den Bus.", "Sie wohnt in Berlin.", "Er kommt aus dem Kino."],
    ),
    "genitive-preposition": (
        ["Wegen des Wetters bleiben wir hier.", "Während der Pause trinkt er Kaffee."],
        ["Wegen Anna bleiben wir hier.", "Während ich arbeite, schläft er.", "Nach der Pause trinkt er Kaffee."],
    ),
    "separable-verb": (
        ["Wann fängt der Film an?", "Er hat mich gestern angerufen.", "Sie vergisst, das Licht auszumachen."],
        ["Wann beginnt der Film?", "Er hat mich gestern besucht.", "Das Bild hängt an der Wand."],
    ),
    "reflexive-verb": (
        ["Sie erinnert sich an den Urlaub.", "Setz dich bitte!", "Wir treffen uns am Bahnhof.",
         "Ich habe mir die Hände gewaschen."],
        ["Er sieht mich.", "Sie besucht uns morgen.", "Ich wasche das Auto.", "Ich bat ihn, mir zu antworten."],
    ),
    "zu-infinitive": (
        ["Es ist schwer, früh aufzustehen.", "Ich habe vergessen, die Tür zu schließen."],
        ["Ich muss früh aufstehen.", "Er lernt, um die Prüfung zu bestehen.", "Du brauchst nicht zu warten."],
    ),
    "verb-preposition": (
        ["Ich warte auf den Bus.", "Sie denkt oft an ihren Bruder.", "Worauf wartest du?",
         "Er hat an dem Kurs teilgenommen.", "Denkst du an deinen Bruder?", "Sie schreibt eine Karte an ihre Tante.",
         "Er gewöhnt sich an die Hitze."],
        ["Ich warte auf dem Bahnhof.", "Das Buch liegt auf dem Tisch.", "Wir fahren mit dem Bus.",
         "Sie hält den Brief von ihrem Vater in der Hand."],
    ),
    "w-question": (
        ["Warum lachst du?", "Mit wem hast du gesprochen?", "Wie alt ist deine Schwester?"],
        ["Lachst du?", "Ich weiß, warum du lachst.", "Weißt du, warum er lacht?"],
    ),
    "yes-no-question": (
        ["Ist das dein Hund?", "Hast du gut geschlafen?", "Kommt ihr morgen?"],
        ["Wo ist dein Hund?", "Das ist dein Hund.", "Komm morgen!"],
    ),
    "imperativ": (
        ["Komm bitte her!", "Gib mir das Buch.", "Nehmen Sie Platz!", "Ruf mich morgen an!", "Macht die Tür zu!",
         "Hör auf, mit deinem Auto anzugeben!", "Schlage den Nagel in das Brett.",
         "Verachte niemanden!", "Vergiss das nicht!"],
        ["Kommst du her?", "Er gibt mir das Buch.", "Nehmen Sie Platz?", "Ich hab Hunger.", "Ruhe bitte!"],
    ),
    "es-gibt": (
        ["Es gibt hier viele gute Restaurants.", "Gibt es noch Kaffee?", "Gestern gab es ein Gewitter."],
        ["Er gibt mir einen Kaffee.", "Es ist kalt.", "Es regnet."],
    ),
    "adjective-ending": (
        ["Ich habe einen kleinen Hund.", "Kaltes Wasser ist gesund."],
        ["Mein Hund ist klein.", "Das Wasser ist kalt.", "Er läuft schnell.", "Heute ist der 6. Juni.",
         "Wo sind deine Schlüssel?"],
    ),
    "negation": (
        ["Ich verstehe dich nicht.", "Wir haben keinen Hund."],
        ["Ich verstehe dich.", "Wir haben einen Hund.", "Sie kann nicht nur singen, sondern auch tanzen."],
    ),
}

POSITIVE = [(rule, s) for rule, (good, _) in CASES.items() for s in good]
NEGATIVE = [(rule, s) for rule, (_, bad) in CASES.items() for s in bad]


def test_every_rule_has_enough_examples():
    assert {f"de-{rule}" for rule in CASES} == set(RULES)
    assert len(RULES) == 50
    for good, bad in CASES.values():
        assert len(good) >= 1 and len(bad) >= 2


@pytest.mark.parametrize(("rule", "sentence"), POSITIVE)
def test_matches(german_rules_of, rule, sentence):
    assert rule in german_rules_of(sentence)


@pytest.mark.parametrize(("rule", "sentence"), NEGATIVE)
def test_does_not_match(german_rules_of, rule, sentence):
    assert rule not in german_rules_of(sentence)


@pytest.mark.parametrize(
    ("rule", "sentence", "expected"),
    [
        ("separable-verb", "Ich stehe jeden Tag um sechs Uhr auf.", [["stehe", "auf"]]),
        ("perfekt", "Gestern habe ich einen Brief geschrieben.", [["habe", "geschrieben"]]),
        ("passiv", "Das Problem ist schon gelöst worden.", [["gelöst", "worden"]]),
        ("relativsatz", "Der Mann, der nebenan wohnt, ist Arzt.", [["der", "wohnt"]]),
        ("purpose-clause", "Sie spart Geld, um ein Auto zu kaufen.", [["um", "zu", "kaufen"]]),
        ("conditional-real", "Wenn es regnet, bleiben wir zu Hause.", [["Wenn", "regnet", "bleiben"]]),
        ("verb-preposition", "Ich freue mich auf das Wochenende.", [["freue", "auf"]]),
        ("two-way-preposition", "Ich lege das Buch auf den Tisch.", [["auf", "den", "Tisch"]]),
        ("je-desto", "Je mehr ich lerne, desto besser verstehe ich dich.", [["Je", "mehr", "desto", "besser"]]),
        ("inversion", "Gestern habe ich einen Brief geschrieben.", [["habe", "ich"]]),
    ],
)
def test_highlighted_words(matched_words, rule, sentence, expected):
    assert matched_words(sentence, f"de-{rule}", "de") == expected
