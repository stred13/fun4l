import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Page, type SavedWord, type WordSentence } from '../api'
import { STATUS_LABELS, wordClass } from '../grammar-terms'
import { useLanguageOf } from '../language'
import { graphOf, Link, navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { SentenceText } from '../SentenceText'
import { ErrorMessage, Loading, pageFrom, useTitle } from '../ui'
import { Meanings } from './Meanings'

export function WordPage({ id }: { id: string }) {
  const { data: word, error, setData } = useLoad<SavedWord>(`/vocabulary/${id}`)
  const [editing, setEditing] = useState(false)
  const action = useAction()
  useTitle(word?.lemma ?? 'Word')
  useLanguageOf(word)
  if (!word) return <Loading error={error} />

  const otherStatus = word.status === 'KNOWN' ? 'LEARNING' : 'KNOWN'
  const changeStatus = () =>
    action.run(async () => setData(await request<SavedWord>('PATCH', `/vocabulary/${id}`, { status: otherStatus })))

  function remove() {
    if (!window.confirm('Delete this word from your vocabulary? Your cards stay.')) return
    void action.run(async () => {
      await request('DELETE', `/vocabulary/${id}`)
      navigate('/vocabulary', { replace: true })
    })
  }

  return (
    <>
      <Link href="/vocabulary">← All words</Link>
      <h1 lang={word.language}>{word.lemma}</h1>
      <p>
        {wordClass(word.pos)} <span className="badge">{STATUS_LABELS[word.status]}</span>
      </p>
      <p>
        <Link href={graphOf(word.lemma)}>Show in the graph</Link>
      </p>
      {editing ? (
        <EditMeanings
          word={word}
          onCancel={() => setEditing(false)}
          onSaved={(saved) => {
            setData(saved)
            setEditing(false)
          }}
        />
      ) : (
        <>
          <dl className="panel">
            {word.meaningEn && (
              <>
                <dt>English</dt>
                <dd lang="en">{word.meaningEn}</dd>
              </>
            )}
            {word.meaningVi && (
              <>
                <dt>Tiếng Việt</dt>
                <dd lang="vi">{word.meaningVi}</dd>
              </>
            )}
          </dl>
          <div className="actions">
            <button onClick={changeStatus} disabled={action.busy}>
              Mark as {STATUS_LABELS[otherStatus].toLowerCase()}
            </button>
            <button onClick={() => setEditing(true)}>Edit meanings</button>
            <button onClick={remove} disabled={action.busy}>
              Delete
            </button>
          </div>
        </>
      )}
      <ErrorMessage>{action.error}</ErrorMessage>
      <Sentences wordId={id} />
    </>
  )
}

type EditProps = { word: SavedWord; onSaved: (word: SavedWord) => void; onCancel: () => void }

function EditMeanings({ word, onSaved, onCancel }: EditProps) {
  const [meanings, setMeanings] = useState({ meaningEn: word.meaningEn ?? '', meaningVi: word.meaningVi ?? '' })
  const { busy, error, run } = useAction()

  function save(event: FormEvent) {
    event.preventDefault()
    void run(async () => onSaved(await request<SavedWord>('PATCH', `/vocabulary/${word.id}`, meanings)))
  }

  return (
    <form className="panel" onSubmit={save} aria-label="Edit meanings">
      <Meanings values={meanings} onChange={setMeanings} />
      <ErrorMessage>{error}</ErrorMessage>
      <div className="actions">
        <button className="primary" disabled={busy}>
          Save
        </button>
        <button type="button" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}

function Sentences({ wordId }: { wordId: string }) {
  const page = pageFrom(useLocation().params)
  const { data, error } = useLoad<Page<WordSentence>>(`/vocabulary/${wordId}/sentences?page=${page}`)
  return (
    <section aria-labelledby="word-sentences">
      <h2 id="word-sentences">My sentences with this word{data && ` (${data.totalItems})`}</h2>
      {!data && <Loading error={error} />}
      {data?.totalItems === 0 && <p>None of your sentences has this word now.</p>}
      <ul className="cards">
        {data?.items.map((sentence) => (
          <li key={sentence.sentenceId}>
            <p className="example">
              <SentenceText text={sentence.text} highlights={sentence.spans} />
            </p>
            {sentence.note && <p className="note">{sentence.note}</p>}
            <Link
              className="small"
              href={`/texts/${sentence.textId}?sentence=${sentence.sentenceId}`}
              aria-label={`Open the card of: ${sentence.text}`}
            >
              Open the card
            </Link>
          </li>
        ))}
      </ul>
      {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/vocabulary/${wordId}?page=${p}`} />}
    </section>
  )
}
