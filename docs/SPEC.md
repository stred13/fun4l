# Grammar Graph: specification, version 1

A personal web app for learning English and German grammar and vocabulary from my own sentences. I paste text, the app finds the grammar rules and words in each sentence, and I explore my collection by rule, by graph and by search.

In the app, a saved text is called a **card**: the words themselves, with their note, source, analysis and collection. This file, the API and the code say *text*.

## 1. Scope

**In version 1**

- English and German texts, one user, runs on my own computer
- Add a text, see its grammar and vocabulary, correct the analysis
- Rule pages, a small graph, vocabulary list, fast search
- Import many texts at once from a text file of Anki
- Read the text of a PDF file
- A graph of all sentences with a word, phrasal verb or collocation that I choose
- Rule explanations in English and Vietnamese
- A library of English sentences and conversations, and of German sentences, from open sources, sorted by topic
- A dataset of phrasal verbs and collocations, which are found in my texts and in the library
- Collections of texts

**Not in version 1. Do not build these:**

- Finnish (planned next, so keep everything that depends on the language separate)
- Login, multiple users, cloud deployment, mobile app
- Paid services or AI APIs
- Flashcards, exercises, Anki export, importing other dictionaries than the phrases of US-15, importing web pages, film or YouTube transcripts, reading Word files or scanned pages

## 2. Technology

| Part | Choice |
| --- | --- |
| Backend | Java, stable Spring Boot, Gradle, Spring Data JPA, Liquibase |
| Analysis service | Python 3.13, FastAPI, spaCy 3.8 with `en_core_web_sm` and `de_core_news_sm`, pytest |
| Reading PDF files | Apache PDFBox, in the backend |
| Reading the library files | Apache Commons Compress, in the backend, because Tatoeba uses bzip2 |
| Database and search | PostgreSQL with the `pg_trgm` and `unaccent` extensions |
| Frontend | React with Vite and TypeScript, plain CSS, Cytoscape.js for the graph |
| Running it | Docker Compose: `db`, `langrot-analyzer`, `langrot-backend`, `langrot-frontend` |

Rules for the architecture:

- The browser talks only to the backend. The backend talks to the database and the analyzer.
- The analyzer is stateless: it receives text and returns results. It never touches the database.
- After installation, everything works without internet. The only exception is "Get content" in the library (US-14). What it downloaded works without internet too.
- All ports bind to `127.0.0.1`, because there is no login.

Repository layout:

```
langrot-backend/   Spring Boot
langrot-analyzer/  FastAPI and spaCy
langrot-frontend/  React
docs/SPEC.md       this file
compose.yaml
CLAUDE.md
```

## 3. User stories

### US-1 Add a text

As a learner, I want to paste a sentence or paragraph with my own note, so that I keep it with the reason I saved it.

- The form has the text (required, up to 10,000 characters), a note and a source (both optional).
- "Analyze" and "Save" are two buttons.
- "Analyze" shows the sentences with their rules and words below the form, but saves nothing. I can change the text and analyze it again. When the text changes, the old result disappears.
- "Save" analyzes the text and saves it, also if I did not press "Analyze" before. Then the saved text is shown, split into sentences.
- Blank text is rejected with a clear message.
- If the analyzer is unavailable, "Analyze" says so. "Save" still saves the text with status `PENDING`, and I can press "Analyze again".

### US-2 See the grammar in a sentence

As a learner, I want to see every grammar rule in a sentence, so that I understand how it is built.

- All detected rules are listed, not only the first.
- Selecting a rule highlights its matching words, including words that are not next to each other.
- If no rule is found, the page says so.

### US-3 Correct the analysis

As a learner, I want to add or remove rules on a sentence, so that my collection stays correct.

- I can remove a wrong rule, or add a missing one from the catalog.
- Each tag shows whether the app or I added it.
- "Analyze again" replaces only automatic tags. Rules I added stay, and rules I removed do not come back.

### US-4 Read a rule page

As a learner, I want to open a rule and see all my examples, so that I learn it from sentences I know.

- The page shows the name, structure, and an explanation in English and Vietnamese.
- It lists my sentences for that rule, newest first, 20 per page, with matching words highlighted.
- Each example links to its full text and shows my note.
- I can edit both explanations.

### US-5 Explore the graph

As a learner, I want to see sentences and rules as a graph, so that I notice how rules work together.

- Opening it from a sentence shows that sentence linked to all of its rules.
- Selecting a rule adds the sentences that use it. Selecting a sentence adds its rules.
- Rules and sentences look different, and rules sharing a sentence are connected through it.
- At most 50 nodes are shown. If more exist, the page says how many are hidden.
- A switch hides basic rules (`basic = true` in the catalog).
- If a selected sentence belongs to a text with more sentences, I can show its full context: the whole text, with this sentence marked. This works in every graph (US-5, US-10 and US-11).

### US-6 Collect vocabulary

As a learner, I want to save words with their meanings, so that I remember them in context.

- Selecting a word shows its base form, word class and form in this sentence.
- I can save it with an English meaning, a Vietnamese meaning, or both.
- A saved word has a status: `LEARNING` or `KNOWN`.
- A word's page lists every sentence where it appears in any form, such as *go*, *went* and *gone*.

### US-7 Search

As a learner, I want one search box for my collection, so that I find an example quickly.

- Results appear as I type, after a 200 ms pause and at least 2 characters.
- Results are grouped: sentences, rules, vocabulary.
- *go* finds *went* and *gone*; *went* also finds *go*.
- *mark* finds *market* (beginning of a word).
- Text and notes are both searched. *dieu kien* finds *điều kiện*.
- If nothing matches, a small typing mistake such as *markt* still finds *market*.
- I can filter sentences by rule.
- The API answers in under 100 ms with 100,000 sentences on my computer.

### US-8 Edit and delete

As a learner, I want to manage my texts, so that my collection stays useful.

- I can edit the note and source without a new analysis.
- Editing the text itself warns that my corrections on it will be lost, then analyzes it again.
- Deleting a text asks for confirmation, and removes its sentences and tags. Saved vocabulary stays.

### US-9 Import notes from Anki

As a learner, I want to import the notes that I have in Anki, so that I can add many texts at once.

- I can choose a `.txt` file of up to 5 MB that Anki exported as "Notes in Plain Text", without "Include HTML and media references". "Cards in Plain Text" works too, except for cloze notes, where Anki has already removed the words. No other format can be imported.
- The app follows the lines at the top of the file (`#separator`, `#html`, `#deck`, `#tags`, and the columns of the GUID, note type, deck and tags). A file without them, as older versions of Anki write it, has tabs between the fields.
- The first field becomes the text. All other fields become the note, each on its own line. The tags become the source. The GUID and note type are not used.
- A new text goes into the collection with the name of its deck, which is created if I do not have it. Without a deck name, it goes into the collection that is open. The result links to the collections if there are others than the open one.
- Cloze notes become normal sentences: *She {{c1::went::verb}} home* is saved as *She went home*. References to sounds are removed.
- A file with HTML, an Anki package (`.apkg`) or another kind of file is refused, and the message says how to export it.
- Before the import I choose what happens to a text that I already have: skip it (the default), update it, or add it again. An update replaces the note and source, but an empty one keeps the saved value. It does not touch my corrections.
- All notes are imported with one click, and analyzed in the background. I see how many are still waiting.
- The result says how many texts were added, updated and skipped. A note with a problem is listed with its line in the file and the reason, and does not stop the others.
- If the analyzer is unavailable, the texts are still saved with status `PENDING`, and one button analyzes all waiting texts.

### US-10 See a word or phrase in the graph

As a learner, I want to choose a word, a phrasal verb or a collocation and see all my sentences with it as a graph, so that I learn how it is used.

- On the graph page I can type a word or phrase, such as *went*, *give up* or *make a decision*.
- In a text I can select one word, or several words that belong together, and open them in the graph. A phrasal verb that the app found and a saved word have a link to the graph too.
- The graph shows the word or phrase linked to every sentence that has it, in any form and tense: *give up* finds *gave up*, *has given it up* and *giving up*.
- The words of a phrase may be separated by up to 4 other words, and may change places: *make a decision* finds *the decision was made*. A preposition or particle must come after the word before it, so *give up* does not find *up to now he gave*.
- *a*, *an* and *the* in a phrase are ignored.
- The word is highlighted in the list of sentences, and looks different from sentences and rules in the picture.
- Selecting a sentence adds its rules, and the limit of 50 nodes and the switch for basic rules work as in US-5.
- If no sentence has the word or phrase, the page says so.

### US-11 See all sentences and selected rules in the graph

As a learner, I want to see all my sentences in the graph and choose grammar rules to show with them, so that I can compare how my sentences use these rules.

- The graph page shows my sentences without a start, the newest first.
- I choose how many sentences are shown: 10, 25, 50 (the default), 100, 200 or 500. If there are more, the page says how many are not shown.
- I can select one or more rules. The graph then shows these rules and the sentences that use at least one of them. Without a selected rule it shows all sentences.
- A sentence is linked to every selected rule that it uses, so one sentence can connect several rules.
- A selected rule that no sentence uses is still shown. If there are no sentences at all, the page says so.
- Selecting a sentence shows its text and its selected rules, with links to the full text and to the graph of this sentence (US-5).
- The number and the rules are in the address, so I can go back to the same graph.
- The limit of 50 nodes in US-5 and US-10 does not apply here.

### US-12 Find rules by category

As a learner, I want more grammar rules, sorted into categories, so that I can find a rule and see what belongs together.

- The app knows the 53 English rules of section 6.
- Every rule has a category, such as *Tenses*, and most have a subcategory, such as *Present*, *Past* or *Future*.
- The rules page, the rule choice in the graph, the search filter and the list for adding a missing rule are grouped by category and subcategory.
- The rule page shows the category of the rule.
- The rules of a sentence are listed in the order of the catalog.
- After new rules are added to the app, the texts from before wait for a new analysis. One button analyzes them all, and my corrections stay.

### US-13 Read a PDF file

As a learner, I want to choose a PDF file and get its text, so that I can learn from what I read without copying it by hand.

- In the "Add card" form I can choose a PDF file of up to 20 MB. The app puts all of its text into the text field and says how many pages it read. If the field already has a text, the app asks before it replaces it.
- Nothing is saved yet. I can correct the text or remove parts, then press "Analyze" or "Save".
- Lines that belong together are joined, words that were split at the end of a line are put together, and page numbers are left out.
- If the source field is empty, it gets the name of the file.
- Text from a PDF can have up to 500,000 characters. If it has more than 10,000, "Save" splits it into several texts, at the end of a paragraph or sentence if possible. They are analyzed in the background, and their source says which part they are.
- "Analyze" shows the first 10,000 characters of a longer text, and says so.
- A file that is not a PDF, is damaged, has a password, or has only pictures (such as a scan) is refused with a clear message.

### US-14 Discover content in the library

As a learner, I want to browse English sentences and conversations by category and save the good ones, so that I can learn from more than my own texts.

- The library has two sources: sentences from Tatoeba and conversations from DailyDialog. Each has a button "Get content", which downloads it once. The page shows the licence of each source with a link.
- The download and the analysis run in the background. I can use the app meanwhile and see how many items are still waiting. If the download fails, the page says so, nothing is saved, and I can try again. If the analyzer is unavailable, one button continues the analysis later.
- Every item has one of 13 fixed topics, such as *Travel and transport*. DailyDialog has its own topics. A Tatoeba sentence gets its topic from its tags, or else from a fixed list of words. A sentence that fits no topic or several is left out.
- From Tatoeba the app takes about 20,000 sentences, the same number for each topic, with tagged sentences first. Sentences with vulgar words or with tags such as *vulgar*, *archaic* or *unnatural* are left out. From DailyDialog it takes all conversations, each one once.
- I can filter by type (sentence or conversation), topic, grammar rule, and word or phrase (US-15), in any combination. There are 20 items per page, and the filters are in the address.
- "Save to my cards" makes a normal text with the source and licence filled in. The item then shows a link to this text. If I delete the text, I can save the item again.
- Until I save an item, it is not in my texts, search, rule examples or graph.
- In a saved conversation every turn is a paragraph of its own, without the names of the speakers, so that the analysis is not disturbed.

### US-15 Learn phrasal verbs and collocations

As a learner, I want the app to know phrasal verbs and collocations and to find them in my texts, so that I learn words that belong together.

- The app comes with about 1,900 phrasal verbs and 440 collocations. Every one has at least one definition in English and an example sentence. They come from Wiktionary (CC BY-SA 4.0) or were written for this app, and each one shows where it comes from.
- The analysis of a text, also of one that is not saved, lists the known phrases of each sentence. Selecting one highlights its words and shows its definitions and examples.
- A phrase is found in any form, and also when other words are between its words: *made a very good decision*, *the decision was made*, *call her back*. It does not go across a comma or another mark. If a longer phrase fits, such as *get out of*, the shorter one is not listed.
- Words such as *someone* and *one's* stand for any person: *do one's best* finds *did my best*.
- I can add a phrase with its kind, one or more definitions with an example each, and a Vietnamese meaning if I like. It is then found in all my texts, without a new analysis. A phrase that I already have is refused.
- I can edit the definitions, examples and Vietnamese meaning of every phrase, and delete a phrase. An update of the app does not change or bring back what I edited or deleted.
- The phrases page lists all phrases, 20 per page, with a search and filters for the kind and for my own ones. The page of a phrase lists my sentences that have it.
- The app suggests new collocations: a verb or adjective with a noun that stand together in at least 3 of my sentences, and much more often than by chance. I see examples, and can add a suggestion with a definition or ignore it. Suggestions are only guesses, so they are kept apart from the phrases.

- The library is searched for phrases too. The page of a phrase shows the first 5 library items that have it, which I can save to my texts, and a link to all of them on the Library page.
- On the Library page I can type a word or phrase, also one that the app does not know. It is found in any form, highlighted, and combined with the other filters. An item is found after its analysis, so items from before this feature need a new one, which one button starts.

### US-16 Sort texts into collections

As a learner, I want to put my texts into collections, so that texts about the same thing stay together.

- Every text is in exactly one collection. There is always a default collection, and the texts from before are in it.
- The front page shows all collections with their number of texts, the default one first. I can create as many as I like. Two collections cannot have the same name.
- A collection shows its texts, 20 per page. Texts that I add, read from a PDF or import there go into this collection, except imported texts with a deck name (US-9). An imported text that I already have in any collection counts as a duplicate and stays where it is.
- When I save an item from the library, it goes into the default collection, or into another one that I choose.
- I can move a text to another collection when I edit it. Its analysis and my corrections stay.
- I can rename every collection, and delete every one except the default. If it has texts, the app asks each time: keep them in the default collection, or delete them too, after another confirmation.
- Search, rules, phrases, vocabulary and the graph use the texts of all collections.

### US-17 Choose the language

As a learner, I want to switch between English and German, so that the two languages do not get mixed.

- The header of every screen has a switch with *English* and *German*. The app remembers my choice in this browser, and starts with English.
- Collections, cards, rules, graph, vocabulary, search, phrases and library show only the chosen language.
- Every collection belongs to one language, and each language has its own default collection. Two collections of the same language cannot have the same name. A card can be moved only to a collection of its language.
- A new, imported or PDF text gets the language of its collection. The app does not guess the language.
- Everything from before this feature is English.
- A link to a card, collection, rule, word or phrase of the other language still works, and changes the switch.
- Switching on a page that exists only in one language, such as a card, opens the front page.
- The app itself stays in English. Explanations are in English and Vietnamese for both languages.

### US-18 Learn German grammar and vocabulary

As a learner, I want German texts to work like English ones, so that I learn German from my own sentences too.

- US-1 to US-13 and US-16 work for German, with the 50 rules of section 6.
- The base form of a separable verb includes its particle: in *Ich stehe um sechs Uhr auf*, selecting *stehe* or *auf* shows *aufstehen*, and the word page of *aufstehen* lists this sentence.
- Saved nouns are shown with a capital letter. I can write the article and the plural in the meaning.
- In the graph, *der*, *die*, *das*, *ein* and *eine* in a phrase are ignored, in every form, and so are *sich*, *jemand* and *etwas*. Up to 8 other words may stand between the words of a German phrase, because the verb is often at the end.
- Search finds *Straße* for *strasse*, and *Tür* for *tur*. *ging* also finds *gehen*.

### US-19 Learn German phrases

As a learner, I want the app to know German verbs and phrases that belong together, as in US-15.

- There are three kinds: separable verbs (*aufstehen*), verbs with a preposition (*warten auf*) and collocations (*eine Entscheidung treffen*).
- Every phrase has a definition in English and a German example sentence. Verbs with a preposition also say which case follows.
- They come from Wiktionary (CC BY-SA 4.0) or are written for this app. The goal is at least 500 separable verbs, 150 verbs with a preposition and 200 collocations.
- *jemand*, *etwas* and *sich* in a phrase stand for any person, thing or reflexive pronoun: *sich freuen auf* finds *Ich freue mich auf das Wochenende*.
- The verb of a collocation may stand before or after the other words, with up to 8 words in between, but not across a comma: *Sie trifft morgen eine Entscheidung*, *die Entscheidung wurde getroffen*.
- If a verb with a preposition fits, such as *teilnehmen an*, the separable verb *teilnehmen* is not listed, because the longer phrase counts.
- Everything else works as in US-15: own phrases, editing, deleting, suggestions and the search in the library.

### US-20 Discover German content

As a learner, I want to browse German sentences by topic, as in US-14.

- The German library has one source: Tatoeba. DailyDialog has only English conversations, so the German library has no conversations and no filter for the type.
- The 13 topics are the same. German sentences rarely have tags for a topic, so most get it from a fixed list of German words.
- The app takes up to 1,540 sentences for each topic. Quotes, and sentences with tags such as *quote*, *Old orthography* or *vulgar*, are left out.

## 4. Data model

| Table | Main columns |
| --- | --- |
| `text` | `id`, `language`, `content`, `note`, `source`, `status` (`PENDING`, `ANALYZED`, `FAILED`), `created_at`, `collection_id` |
| `collection` | `id`, `language`, `name` (unique in its language, without regard to upper and lower case), `is_default` (true for exactly one in each language) |
| `sentence` | `id`, `text_id`, `position`, `body`, `lemmas`, `note` (copied from the text for search), `tsv` |
| `sentence_word` | `id`, `sentence_id`, `start_offset`, `end_offset`, `form`, `lemma`, `pos`, `features` |
| `grammar_rule` | `id` (slug such as `past-perfect`), `language`, `name`, `structure`, `explanation_en`, `explanation_vi`, `level`, `basic`, `category`, `subcategory` (optional), `position` (order in the catalog) |
| `sentence_rule` | `id`, `sentence_id`, `rule_id`, `spans` (JSON), `origin` (`AUTO`, `MANUAL`), `removed` |
| `vocabulary` | `id`, `language`, `lemma`, `pos`, `meaning_en`, `meaning_vi`, `status`; unique on `language, lemma, pos` |
| `library_item` | `id`, `language`, `source` (`tatoeba`, `dailydialog`, and `tatoeba-de` for the German sentences), `external_id`, `type` (`SENTENCE`, `CONVERSATION`), `topic`, `content`, `status`, `text_id` (the saved text); unique on `source, external_id` |
| `library_item_rule` | `item_id`, `rule_id` |
| `library_item_words` | `item_id`, `terms` (every form and base form, indexed), `sentences` (JSON with the words of each sentence) |
| `phrase` | `id`, `language`, `kind` (`PHRASAL_VERB`, `COLLOCATION`; for German `SEPARABLE_VERB`, `VERB_PREPOSITION`, `COLLOCATION`), `text`, `match_key` (the words to find, such as `make decision`), `source` (`WIKTIONARY`, `APP`, `MINE`), `meaning_vi`, `hidden`; unique on `language, match_key` |
| `phrase_meaning` | `phrase_id`, `position`, `definition`, `example` |
| `ignored_suggestion` | `language`, `match_key` |

- `sentence_rule` is unique on `sentence_id, rule_id`. If a rule matches twice in a sentence, store both places in `spans`.
- Removing an automatic tag sets `removed = true` instead of deleting the row. That is how it stays removed after a new analysis.
- The graph is built from `sentence_rule` and `sentence_word`. It needs no separate storage.
- The phrases of a sentence are not stored. They are found from `sentence_word` and the rules `phrasal-verb`, `de-separable-verb` and `de-verb-preposition` whenever the sentence is shown.
- The phrases that come with the app are in `langrot-backend/src/main/resources/phrases/`. `langrot-backend/tools/build_phrases.py` makes the Wiktionary files.
- The topics of the library and their words are in `langrot-backend/src/main/resources/library/`.

## 5. Analyzer contract

`POST /analyze`

```json
{ "language": "en", "text": "She has lived in Helsinki since 2019." }
```

Response, with only one word shown:

```json
{
  "sentences": [
    {
      "text": "She has lived in Helsinki since 2019.",
      "words": [
        { "start": 8, "end": 13, "form": "lived", "lemma": "live", "pos": "VERB", "features": "Tense=Past|VerbForm=Part" }
      ],
      "rules": [
        { "id": "present-perfect", "matches": [ [ { "start": 4, "end": 7 }, { "start": 8, "end": 13 } ] ] }
      ]
    }
  ]
}
```

- Offsets are relative to the sentence, and `end` is exclusive.
- Offsets count UTF-16 code units, as Java and JavaScript do. Python counts differently for characters such as emoji, so the analyzer must convert them.
- Each match is a list of spans, because the words may be separated.
- `GET /health` reports whether the model is loaded.
- `language` is `en` or `de`. Another language returns 422.
- For a separable verb, the verb and its particle both have the base form with the particle: *stehe* and *auf* give `aufstehen`, and both are a `VERB`.
- `words` leaves out punctuation, symbols and emoji.
- A blank line always ends a sentence. Blank text returns an empty list of sentences.

## 6. Grammar rules

This section has the English rules first, then the German ones.

spaCy gives word classes, forms and sentence structure. It does not name grammar rules, so each rule is a small detector function over spaCy's output. Keep one function per rule in a registry, so that adding a rule does not change existing ones.

The English rules have a category and, in most cases, a subcategory. The headings below are their names in the app, in this order.

#### Tenses: Present

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `present-simple` | Main verb `VBZ`/`VBP` without an auxiliary, or *do/does* + base verb | yes |
| `present-continuous` | *am/is/are* + `VBG`, not *going to* + verb | yes |
| `present-perfect` | *have/has* + `VBN` | |
| `present-perfect-continuous` | *have/has been* + `VBG` | |

#### Tenses: Past

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `past-simple` | Main verb `VBD` without an auxiliary, or *did* + base verb | yes |
| `past-continuous` | *was/were* + `VBG`, not *going to* + verb | |
| `past-perfect` | *had* + `VBN` | |
| `past-perfect-continuous` | *had been* + `VBG` | |
| `used-to` | *used* directly followed by *to* + base verb, not a passive | |

#### Tenses: Future

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `future-will` | *will* + base verb, also in the passive | yes |
| `be-going-to` | *be going to* + base verb | |
| `future-continuous` | *will be* + `VBG` | |
| `future-perfect` | *will have* + `VBN` | |
| `future-perfect-continuous` | *will have been* + `VBG` | |

#### Modal verbs: Modals

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `modal-verb` | `MD` other than *will* | yes |
| `modal-perfect` | `MD` other than *will* + *have* + `VBN` | |

#### Modal verbs: Similar to modals

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `have-to` | *have* or *have got* with an `xcomp` with *to* and no object | |
| `be-able-to` | *able/unable* + *to* + base verb | |
| `had-better` | *had/'d better* + base verb | |
| `would-rather` | *would/'d rather* before a verb | |

#### Conditionals and wishes: Conditionals

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `conditional-0` | *if* clause; present in both parts | |
| `conditional-1` | *if* clause; *will/can/may* in the main part | |
| `conditional-2` | *if* + past simple; *would/could/might* + base verb | |
| `conditional-3` | *if* + past perfect; *would/could/might have* + `VBN` | |
| `conditional-mixed` | *if* clause; only one of the two parts is about the past | |
| `unless` | *unless* + clause | |

#### Conditionals and wishes: Wishes

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `wish` | *wish* or *if only* + a past form, *would* or *could* | |

#### Passive and causative

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `passive` | `auxpass` child of a verb | |
| `causative` | *have/get* + object + `VBN` | |

#### Clauses: Relative clauses

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `relative-clause` | `relcl` | |

#### Clauses: Noun clauses

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `indirect-question` | `ccomp` that starts with a question word, *if* or *whether*; the subject is before the verb | |
| `reported-speech` | A verb of saying with a `ccomp`, without quotation marks | |

#### Clauses: Adverb clauses

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `time-clause` | `advcl` with a time word; *since* only with a perfect tense in the main part; *by the time* | |
| `reason-clause` | `advcl` with *because*, or *since* without a perfect tense in the main part | |
| `contrast-clause` | `advcl` with *although*, *though* or *whereas* | |
| `purpose-clause` | `advcl` with *to*, *in order to*, or *so that* + clause | |
| `so-such-that` | *so* + adjective or adverb, or *such*, and then *that* + clause | |

#### Comparison: Comparing

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `comparative` | `JJR`/`RBR` | |
| `superlative` | `JJS`/`RBS` | |
| `as-as` | *as* + adjective or adverb + *as*, not *as soon as* or *as well as* | |

#### Comparison: Degree

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `too-enough` | *too* before an adjective or adverb; *enough* with an adjective, adverb or noun | |

#### Verb patterns: -ing and infinitive

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `gerund` | `VBG` used as a noun: subject, object or after a preposition | |
| `verb-to-infinitive` | Verb + `xcomp` with *to*, not *be going to* | |
| `make-let` | *make, let, help, have, see, hear, watch* + object + base verb without *to* | |
| `be-used-to` | *be/get used to*, not followed by a base verb | |

#### Verb patterns: Phrasal verbs

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `phrasal-verb` | `prt`, plus split forms such as *call her back* | |

#### Sentence types: Questions

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `wh-question` | Starts with a question word and ends with *?* | yes |
| `yes-no-question` | Ends with *?*, no question word; the first verb is before the subject | yes |
| `question-tag` | Comma + helper verb + pronoun + *?* after a statement | |

#### Sentence types: Other

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `imperative` | Main verb is `VB` without a subject; no helper verb except *do* | yes |
| `there-is` | *there* as `expl` of *be* | yes |

#### Nouns and pronouns

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `quantifier` | *some, any, much, many, few, several* before a noun; *a lot of, lots of, plenty of* | yes |
| `reflexive-pronoun` | A pronoun that ends in *-self* or *-selves* | |

Where two rules overlap, only the more exact one is used: *used to*, *have to* and *be going to* are not also "verb + to-infinitive", and a question tag does not count as a second tense.

Highlighted words, one span per word:

- Tenses, modals and passive: the verb group (*has*, *lived*).
- Conditionals: *if* and the verb groups of both parts. Mixed conditionals have their own rule.
- Relative clauses: the pronoun, if there is one, and the verb group of the clause.

### Required test sentences

The detected set must equal the expected set exactly.

| Sentence | Expected rules |
| --- | --- |
| If I had known, I would have come earlier. | `conditional-3`, `past-perfect`, `modal-verb`, `modal-perfect`, `comparative` |
| If it rains, we will stay home. | `conditional-1`, `future-will`, `present-simple` |
| If I had more time, I would learn German. | `conditional-2`, `modal-verb`, `past-simple`, `comparative` |
| If you heat ice, it melts. | `conditional-0`, `present-simple` |
| The report that Anna wrote has been sent. | `relative-clause`, `passive`, `present-perfect`, `past-simple` |
| She has lived in Helsinki since 2019. | `present-perfect` |
| I have been waiting for two hours. | `present-perfect-continuous` |
| I was cooking when he called me. | `past-continuous`, `past-simple`, `time-clause` |
| They are building a new school. | `present-continuous` |
| I am going to visit my parents. | `be-going-to` |
| This is the best book I have ever read. | `superlative`, `present-perfect`, `relative-clause`, `present-simple` |
| Learning Finnish is harder than I expected. | `gerund`, `comparative`, `present-simple`, `past-simple` |
| He decided to give up smoking. | `verb-to-infinitive`, `phrasal-verb`, `gerund`, `past-simple` |
| You should call her back. | `modal-verb`, `phrasal-verb` |
| The house was built in 1920. | `passive` |
| I enjoy reading books that make me think. | `gerund`, `relative-clause`, `present-simple`, `make-let` |
| The man who lives next door is a doctor. | `relative-clause`, `present-simple` |
| Your order will be delivered tomorrow. | `passive`, `future-will` |

In a prototype with spaCy 3.8 and `en_core_web_sm`, 14 of these 18 passed. The difficult ones were *I am going to visit*, *Learning Finnish is*, *give up smoking* and *call her back*. Solve them with general patterns, for example a list of common phrasal verbs, and never by matching a test sentence.

Also add, for each rule, at least one new sentence that must match and two similar ones that must not.

### Catalog content

Write the name, structure, level and both explanations in a seed file at `langrot-backend/src/main/resources/catalog/en.yaml`. Load missing rules at startup and update the other fields of existing ones, but never overwrite an explanation, because I may have edited it. Keep each explanation to 2 to 4 short sentences, written for a B1 learner. I will review the Vietnamese.

### German rules

All German rule ids start with `de-`, which is left out in the tables below: `perfekt` is `de-perfekt`. The ids of the two languages can therefore never be the same. The detectors use the labels of spaCy's German model (STTS word classes and TIGER structure).

#### Tenses: Present

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `praesens` | Finite verb in the present, not a helper verb or a modal with an infinitive | yes |
| `present-since` | `praesens` with *seit* + time: *Ich wohne seit drei Jahren hier* | |

#### Tenses: Past

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `perfekt` | Present of *haben/sein* + participle (`VVPP`, `VAPP`, `VMPP`) as `oc` | yes |
| `praeteritum` | Finite verb in the past, not a helper verb or a modal with an infinitive | yes |
| `plusquamperfekt` | *hatte/war* + participle as `oc` | |

#### Tenses: Future

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `futur-1` | Present of *werden* + infinitive | |
| `futur-2` | Present of *werden* + participle + *haben/sein* | |

#### Modal verbs

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `modal-verb` | *können, müssen, dürfen, sollen, wollen, mögen* (also *möchte*) + infinitive, in any tense | yes |
| `brauchen-zu` | *brauchen* + *nicht, kein* or *nur* + *zu* + infinitive | |
| `lassen` | *lassen* + infinitive without *zu* | |

#### Subjunctive

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `konjunktiv-2` | *würde* + infinitive, or *hätte, wäre, könnte* and similar forms without a participle, not *möchte* | |
| `konjunktiv-2-past` | *hätte/wäre* + participle, or *hätte* + two infinitives | |
| `konjunktiv-1` | Present subjunctive in reported speech, only if its form differs from the present | |

#### Conditionals and wishes

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `conditional-real` | *wenn* or *falls* clause without Konjunktiv II | |
| `conditional-unreal` | *wenn* or *falls* clause, `konjunktiv-2` in both parts | |
| `conditional-unreal-past` | *wenn* or *falls* clause, `konjunktiv-2-past` in both parts | |
| `wish` | *ich wünschte* or *wenn ... doch/nur* + Konjunktiv II | |

#### Passive

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `passiv` | *werden* + participle as `oc` | |
| `zustandspassiv` | *sein* + participle of a verb that forms its Perfekt with *haben* | |
| `man` | *man* as subject | yes |

#### Clauses: Relative clauses

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `relativsatz` | `rc` of a noun or pronoun with a relative pronoun (`PRELS`, `PRELAT`) or *wo* | |

#### Clauses: Noun clauses

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `dass-clause` | `KOUS` *dass*, not *so dass* | |
| `indirect-question` | Clause with *ob* or a question word and the verb at the end | |

#### Clauses: Adverb clauses

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `time-clause` | `KOUS` *als, während, nachdem, bevor, bis, sobald, seit, seitdem* | |
| `reason-clause` | `KOUS` *weil* or *da* | |
| `contrast-clause` | `KOUS` *obwohl* | |
| `purpose-clause` | *um* (`KOUI`) + *zu* + infinitive, or *damit* as `KOUS` | |

#### Word order and linking

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `inversion` | Main clause that is a statement, with the subject directly after the finite verb | yes |
| `connector-adverb` | *deshalb, deswegen, darum, trotzdem, außerdem, dann, sonst* directly before the finite verb | |
| `paired-conjunction` | *nicht nur ... sondern auch, entweder ... oder, weder ... noch, sowohl ... als auch* | |

#### Comparison

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `komparativ` | Degree comparative, and *mehr* and *weniger* | |
| `superlativ` | Degree superlative, *am* + *-sten*, and adjectives on *-ste* after an article | |
| `so-wie` | *so* or *genauso* + adjective or adverb + *wie* | |
| `je-desto` | *je* + comparative, then *desto* or *umso* + comparative | |

#### Cases and prepositions

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `dative-object` | `da` child of a verb, not reflexive | |
| `genitive` | `ag` child of a noun that is not a name | |
| `accusative-preposition` | *durch, für, gegen, ohne, um* with a visible case | yes |
| `dative-preposition` | *aus, bei, mit, nach, seit, von, zu* with a visible case | yes |
| `two-way-preposition` | *an, auf, hinter, in, neben, über, unter, vor, zwischen* with a visible case | |
| `genitive-preposition` | *trotz, während, wegen, statt* + genitive | |

#### Verb patterns

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `separable-verb` | `svp`, or a verb with *ge* or *zu* after its particle: *angerufen*, *aufzuhören* | yes |
| `reflexive-verb` | `PRF` that belongs to the subject of the verb | |
| `zu-infinitive` | `PTKZU` or `VVIZU`, not `purpose-clause` or `brauchen-zu` | |
| `verb-preposition` | `op` child of a verb, or a verb and preposition from a list of common pairs | |

#### Sentence types

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `w-question` | Starts with a question word and ends with *?* | yes |
| `yes-no-question` | Ends with *?* and starts with the finite verb | yes |
| `imperativ` | Starts with the verb, ends with *!* or *.*, and has no subject or *Sie* or *wir* after the verb | yes |
| `es-gibt` | *geben* with *es* as subject and an accusative | yes |

#### Nouns and adjectives

| Rule id | Detection hint (spaCy labels) | Basic |
| --- | --- | --- |
| `adjective-ending` | `ADJA` before a noun | yes |
| `negation` | *nicht*, or *kein* before a noun | yes |

Overlaps:

- A passive, a modal, the future and Konjunktiv I and II are not also `praesens` or `praeteritum`. A passive in the Perfekt is also `perfekt`.
- A preposition that belongs to a verb (`verb-preposition`) does not also count for its case. A visible case means an article, a pronoun or a contraction such as *im* and *zum*, so *nach Hause* and *seit drei Jahren* do not count.
- *wenn* is always a condition, never a `time-clause`, because the form does not show the difference.
- Unreal conditions also have their Konjunktiv II rule. In *ich wünschte*, the verb *wünschte* has no rule of its own.
- There is no rule for the accusative object, because almost every sentence has one.

Highlighted words are chosen as in English. A separable verb highlights the verb and its particle, and a subordinate clause its conjunction and verb group.

#### Required German test sentences

The detected set must equal the expected set exactly. The prefix `de-` is left out here too.

| Sentence | Expected rules |
| --- | --- |
| Ich wohne seit drei Jahren in Helsinki. | `praesens`, `present-since` |
| Gestern habe ich einen Brief geschrieben. | `perfekt`, `inversion` |
| Als ich ankam, hatte der Film schon begonnen. | `time-clause`, `praeteritum`, `plusquamperfekt`, `inversion` |
| Morgen werde ich meine Eltern besuchen. | `futur-1`, `inversion` |
| Bis Freitag werde ich das Buch gelesen haben. | `futur-2`, `inversion` |
| Das hättest du mir sagen sollen. | `konjunktiv-2-past`, `modal-verb`, `dative-object`, `inversion` |
| Wenn es regnet, bleiben wir zu Hause. | `conditional-real`, `praesens`, `inversion` |
| Wenn ich mehr Zeit hätte, würde ich Finnisch lernen. | `conditional-unreal`, `konjunktiv-2`, `komparativ`, `inversion` |
| Wenn ich das gewusst hätte, wäre ich früher gekommen. | `conditional-unreal-past`, `konjunktiv-2-past`, `komparativ`, `inversion` |
| Er sagte, er habe keine Zeit. | `praeteritum`, `konjunktiv-1`, `negation` |
| Das Haus wurde 1920 gebaut. | `passiv` |
| Das Problem ist schon gelöst worden. | `passiv`, `perfekt` |
| Die Tür ist geschlossen. | `zustandspassiv` |
| Der Mann, der nebenan wohnt, ist Arzt. | `relativsatz`, `praesens` |
| Ich weiß nicht, ob er heute kommt. | `praesens`, `indirect-question`, `negation` |
| Obwohl es kalt war, gingen wir spazieren. | `contrast-clause`, `praeteritum`, `inversion` |
| Sie spart Geld, um ein Auto zu kaufen. | `praesens`, `purpose-clause` |
| Trotz des Regens gehen wir spazieren. | `praesens`, `genitive-preposition`, `inversion` |
| Ich stehe jeden Tag um sechs Uhr auf. | `praesens`, `separable-verb` |
| Er versucht, mit dem Rauchen aufzuhören. | `praesens`, `zu-infinitive`, `separable-verb`, `verb-preposition` |
| Ich freue mich auf das Wochenende. | `praesens`, `reflexive-verb`, `verb-preposition` |
| Ich lege das Buch auf den Tisch. | `praesens`, `two-way-preposition` |
| Das Auto meines Bruders ist neu. | `praesens`, `genitive` |
| Das ist das beste Buch, das ich je gelesen habe. | `praesens`, `superlativ`, `adjective-ending`, `relativsatz`, `perfekt` |
| Je mehr ich lerne, desto besser verstehe ich dich. | `je-desto`, `praesens`, `komparativ`, `inversion` |
| Kannst du mir bitte helfen? | `yes-no-question`, `modal-verb`, `dative-object` |
| Wo hast du das gekauft? | `w-question`, `perfekt` |
| Mach bitte das Fenster zu! | `imperativ`, `separable-verb` |

As in English, each rule also needs at least one new sentence that must match and two similar ones that must not.

spaCy 3.8 with `de_core_news_sm` gets word order, cases, clauses and verb groups mostly right. These points are corrected in `langrot-analyzer/app/german/corrections.py`, before the detectors run:

- Base forms are sometimes invented, mostly for *du* forms and participles: *kommst* gives *kommsen*, *gewusst* gives *wussen*. A list of verb forms from Wiktionary (`app/german/verbs.txt`, made by `tools/build_german_verbs.py`) comes before the model's answer.
- Commands with *du* are often read as a name (*Mach*, *Komm*) or a statement (*Ruf*).
- *ich arbeite* and *ich habe* in a subordinate clause are sometimes read as Konjunktiv I. That is why `konjunktiv-1` needs a form that differs from the present.
- The particle of a separable verb is found, but the base form does not include it.
- Helper verbs and modals at the start of a question are often read as nouns, and participles such as *bekommen* as infinitives.

The catalog is in `langrot-backend/src/main/resources/catalog/de.yaml`, with the same fields and requirements as `en.yaml`. Structures use German examples. The explanations are written for an A2 to B1 learner of German.

## 7. Search

Use PostgreSQL, not OpenSearch. All search code stays behind a `SearchService` Java interface, so that another engine can replace it later.

PostgreSQL's English stemmer does not connect *went* with *go*. The base forms from spaCy do, so index them as well. This setup was tested on PostgreSQL 16:

```sql
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;

CREATE FUNCTION f_unaccent(text) RETURNS text
  LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
  AS $$ SELECT public.unaccent('public.unaccent'::regdictionary, $1) $$;

ALTER TABLE sentence ADD COLUMN tsv tsvector GENERATED ALWAYS AS (
  setweight(to_tsvector('simple', f_unaccent(lower(body))), 'A') ||
  setweight(to_tsvector('simple', f_unaccent(lower(coalesce(lemmas, '')))), 'B') ||
  setweight(to_tsvector('simple', f_unaccent(lower(coalesce(note, '')))), 'C')
) STORED;

CREATE INDEX sentence_tsv_idx ON sentence USING gin (tsv);
CREATE INDEX sentence_trgm_idx ON sentence USING gin (f_unaccent(lower(body)) gin_trgm_ops);
```

Steps for a query:

1. Lowercase it, remove accents and split it into terms. Treat all input as plain words, never as `tsquery` syntax.
2. For each term, look up its base forms in `sentence_word` (*went* gives *go*). Index `sentence_word` for this lookup.
3. Match each term as a word beginning, or as one of its base forms. All terms must match.
4. Sort by `ts_rank`, then newest first. Return 20 results per page.
5. If there are no results, use trigram similarity (`<%`) on `body`.

Two details that the measurements showed:

- Let PostgreSQL plan each search with its real words (`plan_cache_mode = force_custom_plan`) and without JIT. Otherwise common words take more than 100 ms.
- Some keyboards type an accent as a separate character. Texts and notes are saved with joined characters (Unicode NFC), so that `f_unaccent` can remove the accents.

Rules and vocabulary are small tables, so a simple accent-insensitive match on their names and meanings is enough.

## 8. Backend API

Lists, search, the graph without a start, and requests that create something take `language` (`en` or `de`, default `en`). Requests with the id of a card, collection, rule, word or phrase use its language.

| Method and path | Purpose |
| --- | --- |
| `GET`, `POST /api/collections`; `GET`, `PATCH /api/collections/{id}` | Collections, create, rename |
| `DELETE /api/collections/{id}?texts=` | Delete a collection, and `MOVE` or `DELETE` its texts |
| `POST /api/texts` | Create and analyze. Every request that saves texts takes an optional `collectionId` |
| `POST /api/texts/preview` | Analyze a text without saving it |
| `GET /api/texts?collectionId=&page=`, `GET /api/texts/{id}` | List, and read with sentences, words and tags |
| `PATCH /api/texts/{id}`, `DELETE /api/texts/{id}` | Edit, delete |
| `POST /api/texts/{id}/analyze` | Analyze again |
| `POST /api/texts/import` | Import a text file from Anki (`file`, and `duplicates` = `SKIP`, `UPDATE` or `ADD`) |
| `POST /api/texts/read-pdf` | Read the text of a PDF file (`file`) without saving it |
| `POST /api/texts/parts` | Save a long text as several texts, and analyze them in the background |
| `GET /api/texts/pending`, `POST /api/texts/pending/analyze` | Number of waiting texts, and analyze them in the background |
| `POST /api/sentences/{id}/rules` | Add a manual tag |
| `DELETE /api/sentences/{id}/rules/{ruleId}` | Remove a tag |
| `GET /api/rules`, `GET /api/rules/{id}`, `PATCH /api/rules/{id}` | Catalog in the order of its categories with example counts, rule page, edit explanations |
| `GET /api/rules/{id}/sentences` | Paged examples |
| `GET /api/graph?sentenceId=`, `?ruleId=` or `?words=`, with `&open=` for each opened node and `&hideBasic=` | Nodes, links and the number of hidden nodes |
| `GET /api/graph/sentences?limit=`, with `&rule=` for each selected rule | All sentences, or the sentences with these rules |
| `GET`, `POST /api/vocabulary`; `GET`, `PATCH`, `DELETE /api/vocabulary/{id}` | Vocabulary |
| `GET /api/vocabulary/{id}/sentences` | Paged sentences with the word in any form |
| `GET /api/library` | Sources with their state, topics, and the number of waiting items |
| `POST /api/library/sources/{id}` | Download the content of a source in the background |
| `POST /api/library/analyze` | Continue the analysis of waiting items |
| `GET /api/library/items?type=&topic=&ruleId=&phrase=&page=` | Filtered items |
| `POST /api/library/items/{id}/save` | Save an item as a text |
| `GET /api/phrases?kind=&source=&q=&page=`, `POST /api/phrases` | Phrases, add a phrase |
| `GET`, `PATCH`, `DELETE /api/phrases/{id}`; `GET /api/phrases/{id}/sentences` | One phrase, and my sentences with it |
| `GET /api/phrases/suggestions`, `POST /api/phrases/suggestions/ignore` | Suggested collocations |
| `GET /api/search?q=&ruleId=&page=` | Grouped results |

Return errors as RFC 9457 problem details.

## 9. Screens

1. **Collections:** the front page with all collections; and the page of one, with its cards, "Add card" form with a PDF reader and a preview of the analysis, and the import from Anki
2. **Card:** sentences with highlighted words; rules and word details in a side panel
3. **Rules:** catalog by category with example counts, and the rule page
4. **Graph:** all sentences with selected rules, or opened from a sentence, a rule, or a word or phrase
5. **Vocabulary:** list with a status filter, and the word page
6. **Library:** sources, filters, and items to save
7. **Phrases:** list of phrasal verbs and collocations, suggestions, and the page of a phrase

Every list with several pages has links to the page numbers. With more than 7 pages, it shows the first, the last and the nearest ones, and a field to go to any page.

The search box and the language switch are in the header of every screen. Keep the design simple and usable with a keyboard. Do not use color as the only sign of a difference.

## 10. Milestones

Finish one milestone, with its tests passing, before starting the next.

| # | Result | Done when |
| --- | --- | --- |
| 1 | Analyzer | All 18 test sentences pass, and `/analyze` returns correct offsets, including for text with an emoji |
| 2 | Backend core: US-1, US-2, US-3, US-8 | Integration tests on a real PostgreSQL pass, including "corrections survive a new analysis" |
| 3 | Search API: US-7 | Every search example in US-7 is a passing test, and the time is measured with 100,000 generated sentences |
| 4 | Frontend: texts, corrections, rule pages, search (US-1 to US-4, US-7, US-8) | I can add a text, correct it and find it again in the browser |
| 5 | Vocabulary and graph: US-5, US-6 | All acceptance criteria of US-1 to US-8 are met |
| 6 | Import: US-9 | I can import a text file from Anki with hundreds of notes, and every note is added, updated, skipped or listed as a problem |
| 7 | Word graph: US-10 | I can choose a word, phrasal verb or collocation and see every sentence with it, in any form |
| 8 | Sentence overview: US-11 | I can choose the number of sentences and several rules, and see which sentences connect these rules |
| 9 | More rules in categories: US-12 | Every rule of section 6 has passing test sentences, and the rules are grouped everywhere I choose one |
| 10 | PDF reader: US-13 | I can choose a PDF, correct its text, and save it, also if it is longer than one text can be |
| 11 | Library: US-14 | I can download both sources, find a conversation about travel, and save it to my texts |
| 12 | Phrases: US-15 | I can see the phrasal verbs and collocations in a text with their meanings, and add my own |
| 13 | Collections and phrases in the library: US-16, US-15 | I can sort my texts into collections from the front page, and find *give up* in the library in any form |
| 14 | German analyzer: rules of US-18 | All 28 German test sentences pass, every German rule has its own test sentences, and all English tests still pass |
| 15 | German in the app: US-17, US-18 | I can switch to German, add and correct a German text, and find it by rule, word, search and graph, without seeing it in English |
| 16 | German phrases: US-19 | I can see *aufstehen*, *warten auf* and *eine Entscheidung treffen* in my German texts with their meanings |
| 17 | German library: US-20 | I can download the German sentences, filter them by topic and rule, and save one to my German cards |
