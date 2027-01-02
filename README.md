# Grammar Graph

A personal web app for learning English and German grammar and vocabulary from your own sentences. Paste a text, and the app finds the grammar rules and words in each sentence. You can correct the result, save words, search your collection and explore it as a graph.

## Run the app

You need [Docker Desktop](https://www.docker.com/products/docker-desktop/), and it must be running. Nothing else has to be installed.

In the project folder:

```
docker compose up --build -d
```

The first start downloads and builds everything, so it takes several minutes and needs internet. Then open **http://127.0.0.1:3000**.

| Task | Command |
| --- | --- |
| Start again, without changes to the code | `docker compose up -d` |
| Start after changing the code | `docker compose up --build -d` |
| See what is running | `docker compose ps` |
| Read the logs | `docker compose logs -f` |
| Stop | `docker compose down` |

Your cards and words are kept when you stop the app.

> **Warning:** `docker compose down -v` also deletes the database, with all your cards and words.

## Use the app

Choose **English** or **German** at the top. Collections, cards, rules, words, phrases, the graph, search and the library then show only this language. The browser remembers your choice.

1. **Collections:** the front page shows your collections. Create as many as you like, open one and add cards to it. A card is a text with its note, source and grammar. Without another choice, cards go into the default collection. To move a card, open it and press **Edit**.
2. **Cards:** open a collection, paste a text and press **Analyze** to see its grammar without saving it, or **Save** to analyze and keep it.
3. **Import:** open **Import from Anki** in a collection to add many cards at once. Choose whether cards you already have are skipped, updated or added again.
4. **Grammar:** open a card and select a rule to highlight its words. Remove a wrong rule, or add a missing one. "Analyze again" keeps your corrections.
5. **Words:** click a word in a sentence to see its base form and save it with a meaning.
6. **Rules:** 53 rules for English and 50 for German, grouped into categories such as Tenses › Past. Read the explanations in English and Vietnamese, edit them, and see your own examples.
7. **Graph:** the Graph page shows all your sentences. Choose how many, and tick grammar rules to see which sentences use them. Or press **Show in the graph** on a sentence or a rule, then select nodes to add more. Or type a word or phrase on the Graph page: *give up* shows every sentence with *gave up*, *has given it up* and so on. You can also click a word in a card and press **Make a phrase with this word**.
8. **Search:** type at least 2 characters. *go* also finds *went*, and *dieu kien* finds *điều kiện*.
9. **Library:** press **Get content** to download about 20,000 sentences (Tatoeba) and 12,000 conversations (DailyDialog). For German there are about 20,000 sentences (Tatoeba) and no conversations. Filter them by type, topic, grammar rule, and word or phrase, and press **Save to my cards** to keep the good ones. Only the download needs internet. DailyDialog is for non-commercial use only.
10. **Phrases:** about 2,300 English phrasal verbs and collocations, and about 1,180 German separable verbs, verbs with a preposition and collocations, with definitions and examples. The app finds them in your cards and in the library. Add your own, write a Vietnamese meaning, or look at the suggestions from your sentences.

### Read a PDF

Choose a PDF file (up to 20 MB) in the **Add card** form. Its text appears in the form, so you can check it and remove parts before you press **Analyze** or **Save**. A text of more than 10,000 characters is saved as several cards. Scans do not work, because they are only pictures.

### Import from Anki

1. In Anki, open **File → Export** and choose **Notes in Plain Text (.txt)**.
2. Turn **Include HTML and media references** off. Turn **Include deck name** and **Include tags** on if you want them here.
3. Open a collection here, then **Import from Anki**, and choose the file (up to 5 MB).

| In Anki | Here |
| --- | --- |
| First field | Text |
| All other fields | Note |
| Tags | Source |
| Deck | Collection with the same name, created if you do not have it |

Cards without a deck name go into the open collection. Cloze notes become normal sentences. Packages (`.apkg`), files with HTML and CSV files from other programs do not work.

## Back up your data

With the app running, save everything to a file:

```
docker compose exec db pg_dump -U langrot -d langrot --clean --if-exists -f /tmp/backup.sql
docker compose cp db:/tmp/backup.sql backup.sql
```

To restore it (this replaces the current data):

```
docker compose stop langrot-backend
docker compose cp backup.sql db:/tmp/backup.sql
docker compose exec db psql -U langrot -d langrot -v ON_ERROR_STOP=1 --single-transaction -q -f /tmp/backup.sql
docker compose start langrot-backend
```

## If something does not work

- **The page does not open, or it says the backend cannot be reached:** wait half a minute after the start, then check `docker compose ps` and `docker compose logs langrot-backend`.
- **"Port is already allocated":** another program uses one of the ports 3000, 5432, 8000 or 8080. Stop it, or change the first port number of that service in `compose.yaml`, for example `127.0.0.1:3001:80`.
- **A card says "Not analyzed yet":** the analyzer was not ready. Open the card and press **Analyze again**.

## For development

| Folder | What it is | Address |
| --- | --- | --- |
| `langrot-frontend/` | React app, served by nginx | http://127.0.0.1:3000 |
| `langrot-backend/` | Spring Boot API, owns the data and logic | http://127.0.0.1:8080/swagger-ui/index.html |
| `langrot-analyzer/` | Python service that finds words and grammar rules | http://127.0.0.1:8000/docs |
| `db` in `compose.yaml` | PostgreSQL 17 | 127.0.0.1:5432 |

Run the tests with Docker running:

```
docker compose run --build --rm langrot-analyzer-test
docker compose run --build --rm langrot-frontend-test
```

The backend tests also need Java 21. In PowerShell:

```
cd langrot-backend
.\gradlew.bat build
```

`.\gradlew.bat performanceTest` measures the search with 100,000 sentences.

To run the backend from an IDE, first start the other parts with `docker compose up -d db langrot-analyzer` and stop the one in Docker with `docker compose stop langrot-backend`. Then run `LangrotBackendApplication`.

The full specification is in [docs/SPEC.md](docs/SPEC.md). How the app is built, with diagrams, is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
