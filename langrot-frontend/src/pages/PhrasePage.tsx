import { useState } from 'react'
import { request, useAction, useLoad, type Library, type LibraryItem, type Page, type Phrase, type WordSentence } from '../api'
import { inLanguage, useLanguageOf } from '../language'
import { graphOf, Link, navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { SentenceText } from '../SentenceText'
import { ErrorMessage, Loading, pageFrom, useTitle } from '../ui'
import { LibraryItemCard } from './LibraryItemCard'
import { PhraseForm } from './PhraseForm'
import { KIND_LABELS, PhraseMeanings } from './PhraseMeanings'

export function PhrasePage({ id }: { id: string }) {
  const { data: phrase, error, setData } = useLoad<Phrase>(`/phrases/${id}`)
  const [editing, setEditing] = useState(false)
  const deletion = useAction()
  useTitle(phrase?.text ?? 'Phrase')
  useLanguageOf(phrase)
  if (!phrase) return <Loading error={error} />

  function remove() {
    if (!window.confirm('Delete this phrase? The app will no longer find it in your cards.')) return
    void deletion.run(async () => {
      await request('DELETE', `/phrases/${id}`)
      navigate('/phrases', { replace: true })
    })
  }

  return (
    <>
      <Link href="/phrases">← All phrases</Link>
      <h1 lang={phrase.language}>{phrase.text}</h1>
      <p>
        <span className="badge">{KIND_LABELS[phrase.kind]}</span> <Source phrase={phrase} />
      </p>
      <p>
        <Link href={graphOf(phrase.text)}>Show in the graph</Link>
      </p>
      <div className="panel">
        {editing ? (
          <PhraseForm
            phrase={phrase}
            onCancel={() => setEditing(false)}
            onSaved={(saved) => {
              setData(saved)
              setEditing(false)
            }}
          />
        ) : (
          <>
            <PhraseMeanings meanings={phrase.meanings} meaningVi={phrase.meaningVi} />
            <div className="actions">
              <button onClick={() => setEditing(true)}>Edit</button>
              <button onClick={remove} disabled={deletion.busy}>
                Delete
              </button>
            </div>
          </>
        )}
        <ErrorMessage>{deletion.error}</ErrorMessage>
      </div>
      <MySentences id={id} />
      <InLibrary phrase={phrase} />
    </>
  )
}

function Source({ phrase }: { phrase: Phrase }) {
  if (phrase.source === 'MINE') return <span className="quiet small">Added by me</span>
  if (phrase.source === 'APP') return <span className="quiet small">Written for this app</span>
  return (
    <span className="quiet small">
      From <a href={`https://en.wiktionary.org/wiki/${encodeURIComponent(phrase.text.replaceAll(' ', '_'))}${phrase.language === 'de' ? '#German' : ''}`}>
        Wiktionary
      </a>
      ,{' '}
      <a href="https://creativecommons.org/licenses/by-sa/4.0/">CC BY-SA 4.0</a>
    </span>
  )
}

function MySentences({ id }: { id: string }) {
  const page = pageFrom(useLocation().params)
  const { data, error } = useLoad<Page<WordSentence>>(`/phrases/${id}/sentences?page=${page}`)
  return (
    <section aria-labelledby="sentences">
      <h2 id="sentences">My sentences{data && ` (${data.totalItems})`}</h2>
      {!data && <Loading error={error} />}
      {data?.totalItems === 0 && <p>None of your sentences has this phrase yet.</p>}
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
      {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/phrases/${id}?page=${p}`} />}
    </section>
  )
}

const SHOWN = 5

/** The first examples from the library. The Library page has the rest, with its filters. */
function InLibrary({ phrase: { text, language } }: { phrase: Phrase }) {
  const query = new URLSearchParams({ phrase: text })
  const library = useLoad<Library>(inLanguage('/library', language))
  const { data, error } = useLoad<Page<LibraryItem>>(inLanguage(`/library/items?${query}`, language))
  const isEmpty = library.data?.sources.every((source) => source.items === 0)
  return (
    <section aria-labelledby="in-library">
      <h2 id="in-library">In the library{data && ` (${data.totalItems.toLocaleString('en')})`}</h2>
      {!data && <Loading error={error} />}
      {isEmpty && (
        <p>
          The library is empty. <Link href="/library">Get its content</Link> to see more examples.
        </p>
      )}
      {!isEmpty && data?.totalItems === 0 && <p>Nothing in the library has this phrase.</p>}
      {library.data && library.data.waiting > 0 && (
        <p>
          {library.data.waiting.toLocaleString('en')} library items are not analyzed yet, so some examples can be missing.{' '}
          <Link href="/library">Open the library</Link>
        </p>
      )}
      <ul className="cards">
        {data?.items.slice(0, SHOWN).map((item) => (
          <LibraryItemCard
            key={item.id}
            item={item}
            topic={library.data?.topics.find((topic) => topic.id === item.topic)?.name}
          />
        ))}
      </ul>
      {data && data.totalItems > SHOWN && (
        <p>
          <Link href={`/library?${query}`}>Show all {data.totalItems.toLocaleString('en')} in the library</Link>
        </p>
      )}
    </section>
  )
}
