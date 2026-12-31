# Grammar Graph

Personal web app for learning English grammar and vocabulary from my own sentences. Read `docs/SPEC.md` before planning or changing any feature; it is the source of truth.

## Structure

- `langrot-backend/`: Java, Spring Boot, Gradle. Owns all data and logic.
- `langrot-analyzer/`: Python, FastAPI, spaCy. Stateless text analysis.
- `langrot-frontend/`: React, Vite, TypeScript.
- PostgreSQL stores the data and also does the search.

## Commands

Set the project up so that these work, and update this list if they change.

- Everything: `docker compose up --build`
- Backend tests: `cd langrot-backend && ./gradlew build`
- Search speed with 100,000 sentences: `cd langrot-backend && ./gradlew performanceTest`
- Analyzer tests: `docker compose run --build --rm langrot-analyzer-test`
- Frontend checks (lint, tests and build): `docker compose run --build --rm langrot-frontend-test`

## Working rules

- Work on one milestone from the spec at a time. Stop when it is done and tell me how to try it.
- Write tests from the acceptance criteria. Run them before saying something is finished.
- Do not build anything listed as "Not in version 1".
- Do not add a service, framework or paid API that the spec does not name. Ask first.
- If the spec is unclear or wrong, ask me. When we agree on a change, update the spec too.

## Easy to get wrong

- Text offsets are UTF-16 code units, relative to the sentence.
- "Analyze again" must keep manual tags and keep removed tags removed.
- Never make a grammar test pass by matching its exact sentence.
- Database changes go in a new Liquibase changeset. Never edit one that has already run.
- Backend integration tests use a real PostgreSQL (Testcontainers), because search depends on its extensions.
