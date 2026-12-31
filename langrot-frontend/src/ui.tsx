import { useEffect } from 'react'
import type { TextStatus } from './api'
import { Link } from './router'

export function useTitle(title: string) {
  useEffect(() => {
    document.title = `${title} · Grammar Graph`
  }, [title])
}

export function ErrorMessage({ children }: { children?: string }) {
  return children ? (
    <p role="alert" className="error">
      {children}
    </p>
  ) : null
}

export function Loading({ error }: { error?: string }) {
  return error ? <ErrorMessage>{error}</ErrorMessage> : <p className="quiet">Loading…</p>
}

export function Pager({ page, totalPages, href }: { page: number; totalPages: number; href: (page: number) => string }) {
  if (totalPages < 2) return null
  return (
    <nav className="pager" aria-label="Pages">
      {page > 0 && <Link href={href(page - 1)}>← Previous</Link>}
      <span>
        Page {page + 1} of {totalPages}
      </span>
      {page + 1 < totalPages && <Link href={href(page + 1)}>Next →</Link>}
    </nav>
  )
}

/** Reads a page number from the address. The first page is 0. */
export function pageFrom(params: URLSearchParams) {
  const page = Number(params.get('page'))
  return Number.isInteger(page) && page > 0 ? page : 0
}

export function StatusNote({ status }: { status: TextStatus }) {
  if (status === 'ANALYZED') return null
  return <span className="badge">{status === 'PENDING' ? 'Not analyzed yet' : 'Analysis failed'}</span>
}

export function formatDate(iso: string) {
  return new Date(iso).toLocaleDateString(undefined, { dateStyle: 'medium' })
}
