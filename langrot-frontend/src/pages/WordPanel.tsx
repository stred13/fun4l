import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Page, type SavedWord, type Word } from '../api'
import { describeFeatures, STATUS_LABELS, wordClass } from '../grammar-terms'
import { inLanguage, useLanguage } from '../language'
import { graphOf, Link } from '../router'
import { ErrorMessage, Loading } from '../ui'
import { Meanings } from './Meanings'

/** The details of a word in a sentence, and a form to save it. */
export function WordPanel({ word, onMakePhrase }: { word: Word; onMakePhrase: () => void }) {
  const language = useLanguage()
  const search = new URLSearchParams({ lemma: word.lemma, pos: word.pos })
  const { data, error, reload } = useLoad<Page<SavedWord>>(inLanguage(`/vocabulary?${search}`, language))
  const saved = data?.items[0]
  return (
    <section aria-labelledby="word">
      <h2 id="word">Word</h2>
      <WordDetails word={word} />
      <p>
        <Link href={graphOf(word.lemma)}>Show this word in the graph</Link>
      </p>
      <button onClick={onMakePhrase}>Make a phrase with this word</button>
      {!data && <Loading error={error} />}
      {saved && (
        <>
          <p>
            Saved: {[saved.meaningEn, saved.meaningVi].filter(Boolean).join(' · ')}{' '}
            <span className="badge">{STATUS_LABELS[saved.status]}</span>
          </p>
          <Link href={`/vocabulary/${saved.id}`}>Open the word page</Link>
        </>
      )}
      {data && !saved && <SaveWord word={word} onSaved={reload} />}
    </section>
  )
}

export function WordDetails({ word }: { word: Word }) {
  const language = useLanguage()
  const features = describeFeatures(word.features, language)
  return (
    <dl>
      <dt>Base form</dt>
      <dd lang={language}>{word.lemma}</dd>
      <dt>Word class</dt>
      <dd>{wordClass(word.pos)}</dd>
      <dt>In this sentence</dt>
      <dd>
        <span lang={language}>{word.form}</span>
        {features && ` (${features})`}
      </dd>
    </dl>
  )
}

/** Several words that belong together, such as a phrasal verb or a collocation. */
export function PhrasePanel({ words, onCancel }: { words: Word[]; onCancel: () => void }) {
  const language = useLanguage()
  // Both parts of a separable German verb have the same base form.
  const phrase = [...new Set(words.map((word) => word.lemma))].join(' ')
  return (
    <section aria-labelledby="phrase">
      <h2 id="phrase">Phrase</h2>
      <p>Select the other words of the phrase in the sentence.</p>
      <p role="status">
        <strong lang={language}>{phrase}</strong>
      </p>
      {words.length > 1 && <Link href={graphOf(phrase)}>Show this phrase in the graph</Link>}
      <div className="actions">
        <button onClick={onCancel}>Cancel</button>
      </div>
    </section>
  )
}

function SaveWord({ word, onSaved }: { word: Word; onSaved: () => void }) {
  const language = useLanguage()
  const [meanings, setMeanings] = useState({ meaningEn: '', meaningVi: '' })
  const { busy, error, run, setError } = useAction()

  function save(event: FormEvent) {
    event.preventDefault()
    if (!meanings.meaningEn.trim() && !meanings.meaningVi.trim()) {
      return setError('Enter an English or a Vietnamese meaning.')
    }
    void run(async () => {
      await request('POST', '/vocabulary', { lemma: word.lemma, pos: word.pos, language, ...meanings })
      onSaved()
    })
  }

  return (
    <form onSubmit={save} aria-label="Save this word">
      <Meanings values={meanings} onChange={setMeanings} />
      <ErrorMessage>{error}</ErrorMessage>
      <button className="primary" disabled={busy}>
        Save word
      </button>
    </form>
  )
}
