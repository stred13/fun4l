import { useEffect } from 'react'
import type { TextStatus } from './api'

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
