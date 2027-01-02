# Architecture and technology

This document explains how Grammar Graph is built, and why. What the app does is in [SPEC.md](SPEC.md), which is the source of truth. How to run and use it is in the [README](../README.md).

## 1. Overview

Grammar Graph has four parts, and each one runs in its own Docker container.

```mermaid
flowchart LR
    browser["<b>Browser</b><br/>React app"]
    subgraph computer["Docker Compose, on your own computer"]
        frontend["<b>langrot-frontend</b><br/>nginx, port 3000<br/>Serves the app, passes /api on"]
        backend["<b>langrot-backend</b><br/>Spring Boot, port 8080<br/>All data and logic"]
        analyzer["<b>langrot-analyzer</b><br/>FastAPI and spaCy, port 8000<br/>Finds words and grammar"]
        db[("<b>db</b><br/>PostgreSQL 17, port 5432<br/>Data and search")]
    end
    sources["<b>Tatoeba, Hugging Face</b><br/>Library content"]

    browser -->|HTTP| frontend
    frontend -->|/api| backend
    backend -->|JSON over HTTP| analyzer
    backend -->|SQL| db
    backend -.->|"only for Get content"| sources
```

Four rules shape everything else:

1. **The browser talks only to the backend**, through nginx.
2. **The backend owns all data.** Only the backend uses the database.
3. **The analyzer is stateless.** It receives a text and returns results. It stores nothing.
4. **The app works without internet.** The only exception is **Get content** in the library.

There is no login, so every port is open only to your own computer (`127.0.0.1`).

## 2. Technology

| Part | Technology | Why |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.2, Gradle 9.2 | A stable framework for the API, transactions and database access |
| Database access | Spring Data JPA and `JdbcClient` | JPA for cards and their corrections, plain SQL for search, graph, phrases and library |
| Database changes | Liquibase, with SQL files | Every change is a new file, so existing data is upgraded at startup |
| Database and search | PostgreSQL 17 with `pg_trgm` and `unaccent` | One system for data and search, fast enough for 100,000 sentences |
| Analyzer | Python 3.13, FastAPI, spaCy 3.8 | spaCy finds word classes, base forms and sentence structure, and runs locally |
| Language models | `en_core_web_sm`, `de_core_news_sm` | Small, free, and need no graphics card |
| Frontend | React 19, TypeScript 6, Vite 8, plain CSS | No other library is needed for pages, state or styling |
| Graph drawing | Cytoscape.js 3 | Loaded only when the Graph page opens, because it is big |
| PDF files | Apache PDFBox 3 | Reads the text of a PDF inside the backend |
| Library files | Apache Commons Compress | Tatoeba files use bzip2 |
| Running it | Docker Compose, nginx | One command starts everything |
| Tests | JUnit with Testcontainers, pytest, Vitest with Testing Library | The backend is tested with a real PostgreSQL, because search depends on its extensions |

No paid service or AI API is used.

## 3. Backend

The code is in `langrot-backend/src/main/java/com/fun4l/langrot_backend`. Each feature has its own package, with its controllers, services and data classes.

| Package | Task |
| --- | --- |
| `collection` | Collections of cards |
| `text` | Cards, sentences, words, corrections, and import from Anki and PDF |
| `rule` | The catalog of grammar rules, and the rule pages |
| `phrase` | Known phrases, finding them in sentences, and suggestions |
| `graph` | Nodes and links for the Graph page |
| `search` | Search in sentences, rules and vocabulary |
| `vocabulary` | Saved words |
| `library` | Downloading, analyzing and filtering open content |
| `analyzer` | The HTTP client for the analyzer |
| `web` | Error messages and pages of lists |

The most important dependencies between them:

```mermaid
flowchart TD
    library --> text
    library --> phrase
    graph_["graph"] --> text
    graph_ --> phrase
    vocabulary --> text
    text --> collection
    text <--> rule
    text <--> phrase
    text --> analyzer
    phrase --> analyzer
    library --> analyzer
    search --> tables[("database tables")]
```

- `text` is the centre of the app. It and `rule`, and it and `phrase`, use each other, so they cannot be separated without changes.
- `search` uses no other feature package. It reads the tables directly and stays behind the interface `SearchService`, so that another search engine could replace it.

**Startup.** Before the first request, the backend

1. runs new Liquibase changes,
2. adds new grammar rules from `catalog/en.yaml` and `catalog/de.yaml`,
3. adds new phrases from the files in `phrases/`.

Explanations and phrases that you edited are not overwritten.

**Background work.** Long work runs in virtual threads, in the class `BackgroundJob`. A job never runs twice at the same time. There is no message queue: what is waiting has the status `PENDING` in the database, so nothing is lost after a restart. A stopped job does not start again by itself. A button in the app continues it.

**API.** All addresses start with `/api`. The list is in [section 8 of the spec](SPEC.md#8-backend-api). Errors are RFC 9457 problem details. While the app runs, the API can also be tried at <http://127.0.0.1:8080/swagger-ui/index.html>.

## 4. Analyzer

The analyzer has two endpoints: `POST /analyze` and `GET /health`. For each sentence it returns the words (form, base form, word class, features) and the grammar rules with their places.

```mermaid
flowchart LR
    request["Text and language"] --> split["Split into<br/>paragraphs"]
    split --> model["spaCy model of<br/>the language"]
    model --> corrections["Corrections<br/>(German only)"]
    corrections --> detect["Rule detectors<br/>53 English, 50 German"]
    detect --> result["Sentences, words,<br/>rules with places"]
```

- **Each grammar rule is one Python function**, which is registered with the id of its rule. A new rule does not change the code that runs them.
- **Corrections** repair frequent mistakes of the small German model. They use a list of verb forms from Wiktionary, and join separable verbs: *stehe ... auf* gets the base form *aufstehen*.
- **Places are UTF-16 code units**, counted from the start of the sentence. Java and JavaScript count this way, so the highlighting is also right after an emoji.

The contract is in [section 5 of the spec](SPEC.md#5-analyzer-contract).

## 5. Frontend

The code is in `langrot-frontend/src`. It is a single-page app with few parts:

| File | Task |
| --- | --- |
| `App.tsx` | Header, and which page belongs to which address |
| `router.tsx` | Links and the browser history, without a router library |
| `language.ts` | The chosen language, remembered in the browser |
| `api.ts` | Types and requests for the backend |
| `pages/` | One file for each page or larger part of a page |
| `GraphCanvas.tsx` | Draws the graph with Cytoscape.js |

The app keeps no copy of your data in the browser. Each page asks the backend for what it shows.

## 6. What happens in important cases

### Saving a card

The card is saved first and analyzed second, so your text is never lost when the analyzer has a problem.

```mermaid
sequenceDiagram
    actor You
    participant B as Backend
    participant D as PostgreSQL
    participant A as Analyzer

    You->>B: Save a card
    B->>D: Store the text as PENDING
    B->>A: POST /analyze
    alt The analyzer answers
        A-->>B: Sentences, words, rules
        B->>D: Store the result as ANALYZED
    else The analyzer is not running
        Note over B,D: The text stays PENDING<br/>and can be analyzed later
    else The analyzer cannot process the text
        B->>D: Mark the text as FAILED
    end
    B->>D: Read the card and find its phrases
    B-->>You: The card with its status
```

- The analyzer is always called outside a database transaction, because it can be slow.
- **"Analyze again" keeps your corrections.** A sentence that did not change keeps its row. A rule that you removed stays in the database, marked as removed.

### Finding phrases

Phrases are not stored with a sentence. They are found each time a card is shown, so a phrase that you add works at once in all old cards.

Each language has its own rules for this, in the interface `PhraseLanguage`: which words are ignored, how far apart words may stand, and in which order. `EnglishPhrases` and `GermanPhrases` implement it.

### Searching

1. The words that you type are made lowercase, and their accents are removed: *dieu kien* finds *điều kiện*.
2. Their base forms are looked up in your own sentences: *went* also finds *go*.
3. PostgreSQL full-text search finds the sentences that have all words.
4. If there is no result, similar spellings are searched with trigrams.

### Filling the library

```mermaid
flowchart LR
    button["Get content"] --> download["Download<br/>the files"]
    download --> choose["Choose items by topic,<br/>leave out unwanted ones"]
    choose --> store[("Store as<br/>PENDING")]
    store --> analyze["Analyze one by one<br/>in the background"]
    analyze --> ready[("ANALYZED:<br/>filter by rule<br/>and phrase")]
    ready --> save["Save to my cards"]
```

Each source is a `LibrarySource`: Tatoeba for English, Tatoeba for German, and DailyDialog. Downloaded files are deleted after their content is stored.

## 7. Data model

This shows the tables and their main columns. All columns are in [section 4 of the spec](SPEC.md#4-data-model).

```mermaid
erDiagram
    collection ||--o{ text : contains
    text ||--o{ sentence : "is split into"
    sentence ||--o{ sentence_word : has
    sentence ||--o{ sentence_rule : has
    grammar_rule ||--o{ sentence_rule : "is found as"
    text |o--o{ library_item : "is saved from"
    library_item ||--o{ library_item_rule : has
    grammar_rule ||--o{ library_item_rule : "is found as"
    library_item ||--o| library_item_words : has
    phrase ||--o{ phrase_meaning : has

    collection {
        text language
        text name
        boolean is_default
    }
    text {
        text language
        text content
        text status
    }
    sentence {
        text body
        text lemmas
        tsvector tsv "for search"
    }
    sentence_word {
        text form
        text lemma
        text pos
    }
    sentence_rule {
        json spans
        text origin "AUTO or MANUAL"
        boolean removed
    }
    grammar_rule {
        text id
        text language
        text category
    }
    library_item {
        text source
        text topic
        text status
    }
    phrase {
        text language
        text kind
        text match_key
    }
    vocabulary {
        text language
        text lemma
        text meaning_en
        text meaning_vi
    }
    ignored_suggestion {
        text language
        text match_key
    }
```

`vocabulary`, `phrase` and `ignored_suggestion` have no link to the sentences. They are connected through the base forms of the words.

## 8. Main decisions

| Decision | Reason | Price |
| --- | --- | --- |
| A separate Python service for analysis | spaCy exists only for Python | A second language and one more container |
| PostgreSQL for search, no search engine | One system less to run, and typical searches take less than 100 ms with 100,000 sentences | Ranking and spelling help are simpler |
| Grammar found by rules in code, not by an AI service | Free, works offline, and gives the same result every time | Some sentences are analyzed wrongly, so you can correct them |
| Phrases found when a card is shown | New phrases work at once, and no old results must be updated | Some work for each card that is opened |
| Background jobs without a queue | One user and one backend need no more | A job that was stopped must be continued with a button |
| No login | One user on one computer | The app must not be opened to a network |

## 9. Adding to the app

**A new grammar rule:** add it to the table in the spec, to `catalog/en.yaml` or `catalog/de.yaml`, and as a function in the analyzer, with its own test sentences.

**A new library source:** write a class that implements `LibrarySource`.

**A new language** needs a part in each place:

1. Analyzer: a spaCy model, rule detectors, and an entry in `app/analysis.py` and `app/main.py`.
2. Backend: the code in `Language.java`, a file in `catalog/`, a `PhraseLanguage`, phrase files, library topics and a source.
3. Database: a default collection for the language, in a new Liquibase file.
4. Frontend: the switch and the names of the grammar terms.
