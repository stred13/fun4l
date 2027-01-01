import { useState, type FormEvent } from 'react'
import { Link, navigate } from './router'

/** With more pages than this, some numbers are left out and a field goes to any page. */
const MAX_LINKS = 7

type Props = { page: number; totalPages: number; href: (page: number) => string }

/** Links to the pages of a list. The first page is 0 in the address, but 1 for the learner. */
export function Pager({ page, totalPages, href }: Props) {
  if (totalPages < 2) return null
  return (
    <nav className="pager" aria-label="Pages">
      {page > 0 && <Link href={href(Math.min(page, totalPages) - 1)}>← Previous</Link>}
      <ol>
        {pagesToShow(page, totalPages).map((number, i, all) => (
          <li key={number}>
            {i > 0 && number > all[i - 1]! + 1 && <span>…</span>}
            <Link
              href={href(number)}
              aria-label={`Page ${number + 1}`}
              aria-current={number === page ? 'page' : undefined}
            >
              {(number + 1).toLocaleString('en')}
            </Link>
          </li>
        ))}
      </ol>
      {page + 1 < totalPages && <Link href={href(page + 1)}>Next →</Link>}
      {totalPages > MAX_LINKS && <GoToPage key={page} page={page} totalPages={totalPages} href={href} />}
    </nav>
  )
}

/** All pages, or the first, the last and the ones around the current page. */
function pagesToShow(page: number, totalPages: number) {
  const all = Array.from({ length: totalPages }, (_, number) => number)
  if (totalPages <= MAX_LINKS) return all
  return all.filter((number) => number === 0 || number === totalPages - 1 || Math.abs(number - page) <= 2)
}

function GoToPage({ page, totalPages, href }: Props) {
  const [value, setValue] = useState(String(page + 1))

  function go(event: FormEvent) {
    event.preventDefault()
    const number = Math.round(Number(value))
    if (!value.trim() || Number.isNaN(number)) return
    navigate(href(Math.min(Math.max(number, 1), totalPages) - 1))
  }

  return (
    <form onSubmit={go} noValidate>
      <label>
        Go to page
        <input type="number" min={1} max={totalPages} value={value} onChange={(e) => setValue(e.target.value)} />
      </label>
      <span>of {totalPages.toLocaleString('en')}</span>
      <button>Go</button>
    </form>
  )
}
