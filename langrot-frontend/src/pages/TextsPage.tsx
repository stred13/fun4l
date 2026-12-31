import { useLoad, type Page, type Pending, type TextSummary } from '../api'
import { Link, useLocation } from '../router'
import { formatDate, Loading, pageFrom, Pager, StatusNote, useTitle } from '../ui'
import { AddText } from './AddText'
import { ImportTexts } from './ImportTexts'

export function TextsPage() {
  useTitle('Texts')
  const page = pageFrom(useLocation().params)
  const { data, error, reload } = useLoad<Page<TextSummary>>(`/texts?page=${page}`)
  const pending = useLoad<Pending>('/texts/pending')
  return (
    <>
      <h1>Texts</h1>
      <AddText
        onSavedParts={() => {
          reload()
          pending.reload()
        }}
      />
      <ImportTexts pending={pending.data} reloadPending={pending.reload} onChanged={reload} />
      <section aria-labelledby="your-texts">
        <h2 id="your-texts">Your texts</h2>
        {!data && <Loading error={error} />}
        {data?.totalItems === 0 && <p>You have no texts yet. Add the first one above.</p>}
        <ul className="cards">
          {data?.items.map((text) => (
            <li key={text.id}>
              <Link href={`/texts/${text.id}`} className="clamp">
                {text.content}
              </Link>
              {text.note && <p className="note">{text.note}</p>}
              <p className="quiet small">
                {formatDate(text.createdAt)}
                {text.source && ` · ${text.source}`} <StatusNote status={text.status} />
              </p>
            </li>
          ))}
        </ul>
        {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/texts?page=${p}`} />}
      </section>
    </>
  )
}
