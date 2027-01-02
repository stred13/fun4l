import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Page, type Phrase, type Suggestion } from '../api'
import { inLanguage, useLanguage } from '../language'
import { Link, navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { SentenceText } from '../SentenceText'
import { ErrorMessage, Loading, pageFrom, useTitle } from '../ui'
import { PhraseForm } from './PhraseForm'
import { KINDS, kindsOf, KIND_LABELS } from './PhraseMeanings'

const openPhrase = (phrase: Phrase) => navigate(`/phrases/${phrase.id}`)

/** All phrases of the language. The address holds the search and the filters. */
export function PhrasesPage() {
  const language = useLanguage()
  useTitle('Phrases')
  return (
    <>
      <h1>Phrases</h1>
      <p>{kindsOf(language)} that the app finds in your cards.</p>
      <details className="panel">
        <summary>Add a phrase</summary>
        <PhraseForm onSaved={openPhrase} />
      </details>
      <Suggestions />
      <PhraseList />
    </>
  )
}

function PhraseList() {
  const language = useLanguage()
  const { params } = useLocation()
  const page = pageFrom(params)
  const filters = new URLSearchParams()
  for (const name of ['q', 'kind', 'source']) {
    const value = params.get(name)
    if (value) filters.set(name, value)
  }
  const query = filters.get('q') ?? ''
  const address = (base: URLSearchParams, toPage: number) => {
    const next = new URLSearchParams(base)
    if (toPage > 0) next.set('page', String(toPage))
    return next.size > 0 ? `?${next}` : ''
  }
  const { data, error } = useLoad<Page<Phrase>>(inLanguage(`/phrases${address(filters, page)}`, language))

  function filter(name: string, value: string) {
    const next = new URLSearchParams(filters)
    if (value) next.set(name, value)
    else next.delete(name)
    navigate(`/phrases${address(next, 0)}`, { replace: true })
  }

  return (
    <section aria-labelledby="all-phrases">
      <h2 id="all-phrases">All phrases{data && ` (${data.totalItems.toLocaleString('en')})`}</h2>
      <div className="filters">
        <SearchField key={query} query={query} onSearch={(value) => filter('q', value)} />
        <label>
          Kind
          <select value={filters.get('kind') ?? ''} onChange={(e) => filter('kind', e.target.value)}>
            <option value="">{kindsOf(language)}</option>
            {KINDS[language].map(({ kind, many }) => (
              <option key={kind} value={kind}>
                {many}
              </option>
            ))}
          </select>
        </label>
        <label>
          Added by
          <select value={filters.get('source') ?? ''} onChange={(e) => filter('source', e.target.value)}>
            <option value="">Anyone</option>
            <option value="MINE">Me</option>
          </select>
        </label>
      </div>
      {!data && <Loading error={error} />}
      {data?.totalItems === 0 && <p>No phrases found.</p>}
      <ul className="cards">
        {data?.items.map((phrase) => (
          <li key={phrase.id}>
            <Link href={`/phrases/${phrase.id}`} lang={language}>
              {phrase.text}
            </Link>{' '}
            <span className="badge">{KIND_LABELS[phrase.kind]}</span>{' '}
            {phrase.source === 'MINE' && <span className="badge">Added by me</span>}
            <p lang="en">{phrase.meanings[0]?.definition}</p>
            {phrase.meaningVi && <p lang="vi">{phrase.meaningVi}</p>}
            <p className="quiet small" lang={language}>
              {phrase.meanings[0]?.example}
            </p>
          </li>
        ))}
      </ul>
      {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/phrases${address(filters, p)}`} />}
    </section>
  )
}

function SearchField({ query, onSearch }: { query: string; onSearch: (query: string) => void }) {
  const [text, setText] = useState(query)
  function search(event: FormEvent) {
    event.preventDefault()
    onSearch(text.trim())
  }
  return (
    <form onSubmit={search}>
      <label>
        Find a phrase
        <input type="search" maxLength={100} placeholder="Press Enter to search" value={text} onChange={(e) => setText(e.target.value)} />
      </label>
    </form>
  )
}

/** Guesses from my sentences, which I can add with a definition or ignore. */
function Suggestions() {
  const language = useLanguage()
  const { data, error, setData } = useLoad<Suggestion[]>(inLanguage('/phrases/suggestions', language))
  const [adding, setAdding] = useState<string>()
  const action = useAction()

  const ignore = (text: string) =>
    action.run(async () => {
      await request('POST', '/phrases/suggestions/ignore', { text, language })
      setData((data ?? []).filter((suggestion) => suggestion.text !== text))
    })

  return (
    <details className="panel">
      <summary>Suggestions from my cards{data && ` (${data.length})`}</summary>
      <p>
        These words often stand together in your sentences. They are only guesses. Add the useful ones with a definition,
        and ignore the others.
      </p>
      {!data && <Loading error={error} />}
      {data?.length === 0 && <p>No suggestions yet. Words must stand together in at least 3 of your sentences.</p>}
      <ErrorMessage>{action.error}</ErrorMessage>
      <ul className="cards">
        {data?.map((suggestion) => (
          <li key={suggestion.text}>
            <strong lang={language}>{suggestion.text}</strong>{' '}
            <span className="quiet small">in {suggestion.count} sentences</span>
            <ul className="meanings">
              {suggestion.examples.map((example) => (
                <li key={example.sentenceId}>
                  <Link href={`/texts/${example.textId}?sentence=${example.sentenceId}`}>
                    <SentenceText text={example.text} highlights={example.spans} />
                  </Link>
                </li>
              ))}
            </ul>
            {adding === suggestion.text ? (
              <PhraseForm
                start={{ text: suggestion.text, example: suggestion.examples[0]?.text ?? '' }}
                onSaved={openPhrase}
                onCancel={() => setAdding(undefined)}
              />
            ) : (
              <div className="actions">
                <button aria-label={`Add ${suggestion.text}`} onClick={() => setAdding(suggestion.text)}>
                  Add with a definition
                </button>
                <button aria-label={`Ignore ${suggestion.text}`} disabled={action.busy} onClick={() => ignore(suggestion.text)}>
                  Ignore
                </button>
              </div>
            )}
          </li>
        ))}
      </ul>
    </details>
  )
}
