import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Page, type SavedWord, type Word } from '../api'
import { describeFeatures, STATUS_LABELS, wordClass } from '../grammar-terms'
import { Link } from '../router'
import { ErrorMessage, Loading } from '../ui'
import { Meanings } from './Meanings'

/** The details of a word in a sentence, and a form to save it. */
export function WordPanel({ word }: { word: Word }) {
  const search = new URLSearchParams({ lemma: word.lemma, pos: word.pos })
  const { data, error, reload } = useLoad<Page<SavedWord>>(`/vocabulary?${search}`)
  const saved = data?.items[0]
  const features = describeFeatures(word.features)
  return (
    <section aria-labelledby="word">
      <h2 id="word">Word</h2>
      <dl>
        <dt>Base form</dt>
        <dd lang="en">{word.lemma}</dd>
        <dt>Word class</dt>
        <dd>{wordClass(word.pos)}</dd>
        <dt>In this sentence</dt>
        <dd>
          <span lang="en">{word.form}</span>
          {features && ` (${features})`}
        </dd>
      </dl>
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

function SaveWord({ word, onSaved }: { word: Word; onSaved: () => void }) {
  const [meanings, setMeanings] = useState({ meaningEn: '', meaningVi: '' })
  const { busy, error, run, setError } = useAction()

  function save(event: FormEvent) {
    event.preventDefault()
    if (!meanings.meaningEn.trim() && !meanings.meaningVi.trim()) {
      return setError('Enter an English or a Vietnamese meaning.')
    }
    void run(async () => {
      await request('POST', '/vocabulary', { lemma: word.lemma, pos: word.pos, ...meanings })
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
