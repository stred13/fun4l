import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import {
  request,
  useAction,
  useLoad,
  type Collection,
  type Library,
  type LibraryItem,
  type LibrarySource,
  type Page,
  type RuleSummary,
} from '../api'
import { inLanguage, useLanguage } from '../language'
import { navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { RuleOptions } from '../RuleOptions'
import { ErrorMessage, Loading, pageFrom, useTitle } from '../ui'
import { LibraryItemCard } from './LibraryItemCard'

const KINDS = { SENTENCE: 'sentences', CONVERSATION: 'conversations' }
const POLL_MS = 2000

const isBusy = (library: Library) => library.analyzing || library.sources.some((s) => s.state === 'DOWNLOADING')

/** Content from open sources. The address holds the filters. */
export function LibraryPage() {
  useTitle('Library')
  const language = useLanguage()
  const { data, error, reload, setData } = useLoad<Library>(inLanguage('/library', language))

  // Keep the page while the state loads again.
  const [shown, setShown] = useState(data)
  if (data && data !== shown) setShown(data)
  const library = data ?? shown

  // Each answer is a new object, so this asks again until the work is done.
  useEffect(() => {
    if (!data || !isBusy(data)) return
    const timer = window.setTimeout(reload, POLL_MS)
    return () => window.clearTimeout(timer)
  }, [data, reload])

  const content = language === 'de' ? 'German sentences' : 'English sentences and conversations'
  return (
    <>
      <h1>Library</h1>
      <p>Find {content} by topic, grammar rule or phrase, and save the good ones to your cards.</p>
      {library ? (
        <>
          <ErrorMessage>{error}</ErrorMessage>
          <Sources library={library} onChanged={setData} />
          {library.sources.some((source) => source.items > 0) && <Items library={library} />}
        </>
      ) : (
        <Loading error={error} />
      )}
    </>
  )
}

function Sources({ library, onChanged }: { library: Library; onChanged: (library: Library) => void }) {
  const language = useLanguage()
  const action = useAction()
  const post = (path: string) => action.run(async () => onChanged(await request<Library>('POST', path)))
  const { waiting, analyzing } = library
  const items = `${waiting.toLocaleString('en')} ${waiting === 1 ? 'item' : 'items'}`

  return (
    <section aria-labelledby="sources">
      <h2 id="sources">Sources</h2>
      <ul className="cards">
        {library.sources.map((source) => (
          <li key={source.id}>
            <strong>{source.name}</strong>: {KINDS[source.type]}.{' '}
            <span className="quiet small">
              <a href={source.homepage}>Website</a> · Licence: <a href={source.licenceUrl}>{source.licence}</a>
            </span>
            <SourceState
              source={source}
              disabled={action.busy}
              onDownload={() => post(`/library/sources/${source.id}`)}
            />
          </li>
        ))}
      </ul>
      <ErrorMessage>{action.error}</ErrorMessage>
      {waiting > 0 && (
        <div className="actions">
          {analyzing ? (
            <p>
              Analyzing in the background: {items} left. You can already browse. The filters for rules and phrases find
              more when this is done.
            </p>
          ) : (
            <>
              <p>{items} not analyzed yet, so the filters for rules and phrases can miss them.</p>
              <button disabled={action.busy} onClick={() => post(inLanguage('/library/analyze', language))}>
                Continue the analysis
              </button>
            </>
          )}
        </div>
      )}
    </section>
  )
}

type StateProps = { source: LibrarySource; disabled: boolean; onDownload: () => void }

function SourceState({ source, disabled, onDownload }: StateProps) {
  if (source.state === 'READY') {
    return (
      <p>
        {source.items.toLocaleString('en')} {KINDS[source.type]} in your library.
      </p>
    )
  }
  if (source.state === 'DOWNLOADING') return <p role="status">Downloading… This can take a few minutes.</p>
  return (
    <>
      {source.state === 'FAILED' && (
        <ErrorMessage>The download did not work. Check your internet connection and try again.</ErrorMessage>
      )}
      <div className="actions">
        <button className="primary" disabled={disabled} onClick={onDownload} aria-label={`Get content from ${source.name}`}>
          Get content
        </button>
        <span className="quiet small">Needs internet once.</span>
      </div>
    </>
  )
}

function Items({ library }: { library: Library }) {
  const language = useLanguage()
  const { params } = useLocation()
  const page = pageFrom(params)
  const filters = new URLSearchParams()
  for (const name of ['phrase', 'type', 'topic', 'ruleId']) {
    const value = params.get(name)
    if (value) filters.set(name, value)
  }
  const phrase = filters.get('phrase') ?? ''
  const rules = useLoad<RuleSummary[]>(inLanguage('/rules', language))
  const collections = useLoad<Collection[]>(inLanguage('/collections', language))
  const [collectionId, setCollectionId] = useState<number>()

  const address = (base: URLSearchParams, toPage: number) => {
    const next = new URLSearchParams(base)
    if (toPage > 0) next.set('page', String(toPage))
    return next.size > 0 ? `?${next}` : ''
  }
  const { data, error } = useLoad<Page<LibraryItem>>(inLanguage(`/library/items${address(filters, page)}`, language))

  function filter(name: string, value: string) {
    const next = new URLSearchParams(filters)
    if (value) next.set(name, value)
    else next.delete(name)
    navigate(`/library${address(next, 0)}`, { replace: true })
  }

  const select = (name: string, label: string, all: string, options: ReactNode) => (
    <label>
      {label}
      <select value={filters.get(name) ?? ''} onChange={(e) => filter(name, e.target.value)}>
        <option value="">{all}</option>
        {options}
      </select>
    </label>
  )

  return (
    <section aria-labelledby="content">
      <h2 id="content">Content{data && ` (${data.totalItems.toLocaleString('en')})`}</h2>
      <div className="filters">
        <PhraseField key={phrase} phrase={phrase} onSearch={(value) => filter('phrase', value)} />
        {library.sources.some((source) => source.type === 'CONVERSATION') &&
          select(
            'type',
            'Type',
            'Sentences and conversations',
            <>
              <option value="SENTENCE">Sentences</option>
              <option value="CONVERSATION">Conversations</option>
            </>,
          )}
        {select(
          'topic',
          'Topic',
          'All topics',
          library.topics.map((topic) => (
            <option key={topic.id} value={topic.id}>
              {topic.name}
            </option>
          )),
        )}
        {select('ruleId', 'Grammar rule', 'All rules', <RuleOptions rules={rules.data ?? []} />)}
      </div>
      {collections.data && collections.data.length > 1 && (
        <label className="filter">
          Save cards to
          <select
            value={collectionId ?? collections.data.find((c) => c.isDefault)?.id}
            onChange={(e) => setCollectionId(Number(e.target.value))}
          >
            {collections.data.map((collection) => (
              <option key={collection.id} value={collection.id}>
                {collection.name}
              </option>
            ))}
          </select>
        </label>
      )}
      <ErrorMessage>{rules.error ?? collections.error}</ErrorMessage>
      {!data && <Loading error={error} />}
      {data?.totalItems === 0 && <p>Nothing in the library fits these filters.</p>}
      <ul className="cards">
        {data?.items.map((item) => (
          <LibraryItemCard
            key={item.id}
            item={item}
            topic={library.topics.find((topic) => topic.id === item.topic)?.name}
            collectionId={collectionId}
          />
        ))}
      </ul>
      {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/library${address(filters, p)}`} />}
    </section>
  )
}

function PhraseField({ phrase, onSearch }: { phrase: string; onSearch: (phrase: string) => void }) {
  const language = useLanguage()
  const [text, setText] = useState(phrase)
  function search(event: FormEvent) {
    event.preventDefault()
    onSearch(text.trim())
  }
  return (
    <form onSubmit={search}>
      <label>
        Word or phrase
        <input
          type="search"
          lang={language}
          maxLength={100}
          placeholder={`${language === 'de' ? 'aufstehen' : 'give up'}, then press Enter`}
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
      </label>
    </form>
  )
}
