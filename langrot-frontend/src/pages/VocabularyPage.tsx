import { useLoad, type Page, type SavedWord } from '../api'
import { STATUS_LABELS, wordClass } from '../grammar-terms'
import { inLanguage, useLanguage } from '../language'
import { Link, navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { Loading, pageFrom, useTitle } from '../ui'

export function VocabularyPage() {
  useTitle('Vocabulary')
  const language = useLanguage()
  const { params } = useLocation()
  const status = params.get('status') ?? ''
  const page = pageFrom(params)
  const address = (p: number, s = status) =>
    `/vocabulary?${new URLSearchParams({ ...(s && { status: s }), page: String(p) })}`
  const { data, error } = useLoad<Page<SavedWord>>(inLanguage(address(page), language))
  return (
    <>
      <h1>Vocabulary</h1>
      <label className="filter">
        Show
        <select value={status} onChange={(e) => navigate(address(0, e.target.value), { replace: true })}>
          <option value="">All words</option>
          <option value="LEARNING">{STATUS_LABELS.LEARNING}</option>
          <option value="KNOWN">{STATUS_LABELS.KNOWN}</option>
        </select>
      </label>
      {!data && <Loading error={error} />}
      {data?.totalItems === 0 && (
        <p>{status ? 'No words with this status.' : 'No saved words yet. Select a word in one of your cards to save it.'}</p>
      )}
      <ul className="cards">
        {data?.items.map((word) => (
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
      {data && <Pager page={page} totalPages={data.totalPages} href={(p) => address(p)} />}
    </>
  )
}
