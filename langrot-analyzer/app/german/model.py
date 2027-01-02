"""The German spaCy model, loaded once when the service starts."""

import spacy

from app.german import corrections  # noqa: F401  registers the pipeline step

MODEL_NAME = "de_core_news_sm"

nlp = spacy.load(MODEL_NAME, exclude=["ner"])
nlp.add_pipe("german_corrections", last=True)
