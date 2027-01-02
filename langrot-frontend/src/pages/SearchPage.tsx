import { useState } from 'react'
import { useLoad, type RuleSummary, type SearchResults } from '../api'
import { STATUS_LABELS, wordClass } from '../grammar-terms'
import { inLanguage, useLanguage } from '../language'
import { Link, navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { RuleOptions } from '../RuleOptions'
import { ErrorMessage, pageFrom, useTitle } from '../ui'

export function SearchPage() {
  useTitle('Search')
  const language = useLanguage()
  const { params } = useLocation()
  const query = params.get('q') ?? ''
  const ruleId = params.get('ruleId') ?? ''
  const page = pageFrom(params)
  const rules = useLoad<RuleSummary[]>(inLanguage('/rules', language))

  const address = (changes: { ruleId?: string; page?: number }) => {
    const next = new URLSearchParams({ q: query })
    const rule = changes.ruleId ?? ruleId
    if (rule) next.set('ruleId', rule)
    if (changes.page) next.set('page', String(changes.page))
    return next
  }
  const { data, error } = useLoad<SearchResults>(query ? inLanguage(`/search?${address({ page })}`, language) : null)

  // Keep the last results while the next ones load, so that the page does not flicker while typing.
  const [shown, setShown] = useState(data)
  if (data && data !== shown) setShown(data)
  const results = data ?? shown

  return (
    <>
      <h1>Search</h1>
      {!query && <p>Type at least 2 characters in the search box.</p>}
      <ErrorMessage>{error}</ErrorMessage>
      {query && results && !error && (
        <div aria-busy={!data}>
          <section aria-labelledby="found-sentences">
            <h2 id="found-sentences">Sentences ({results.sentences.totalItems})</h2>
            <label className="filter">
              Only sentences with this rule
              <select
                value={ruleId}
                onChange={(e) => navigate(`/search?${address({ ruleId: e.target.value })}`, { replace: true })}
              >
                <option value="">All rules</option>
                <RuleOptions rules={rules.data ?? []} />
              </select>
            </label>
            {results.similarOnly && <p>Nothing matches exactly. These sentences have similar words.</p>}
            {results.sentences.totalItems === 0 && <p>No sentences found.</p>}
            <ul className="cards">
              {results.sentences.items.map((hit) => (
                <li key={hit.id}>
                  <Link className="example" lang={language} href={`/texts/${hit.textId}?sentence=${hit.id}`}>
                    {hit.text}
                  </Link>
                  {hit.note && <p className="note">{hit.note}</p>}
                </li>
              ))}
            </ul>
            <Pager
              page={page}
              totalPages={results.sentences.totalPages}
              href={(p) => `/search?${address({ page: p })}`}
            />
          </section>
          <section aria-labelledby="found-rules">
            <h2 id="found-rules">Rules ({results.rules.length})</h2>
            {results.rules.length === 0 && <p>No rules found.</p>}
            <ul className="cards">
              {results.rules.map((rule) => (
                <li key={rule.id}>
                  <Link href={`/rules/${rule.id}`}>{rule.name}</Link>
                  <p className="quiet small">{rule.structure}</p>
                </li>
              ))}
            </ul>
          </section>
          <section aria-labelledby="found-words">
            <h2 id="found-words">Vocabulary ({results.vocabulary.length})</h2>
            {results.vocabulary.length === 0 && <p>No saved words found.</p>}
            <ul className="cards">
              {results.vocabulary.map((word) => (
                <li key={word.id}>
                  <Link href={`/vocabulary/${word.id}`} lang={language}>
                    {word.lemma}
                  </Link>{' '}
                  <span className="quiet small">{wordClass(word.pos)}</span>{' '}
                  <span className="badge">{STATUS_LABELS[word.status]}</span>
                  <p>{[word.meaningEn, word.meaningVi].filter(Boolean).join(' · ')}</p>
                </li>
              ))}
            </ul>
          </section>
        </div>
      )}
    </>
  )
}
