import { useRef, useState, type FormEvent } from 'react'
import { navigate, useLocation } from './router'

const PAUSE_MS = 200
const MIN_LENGTH = 2

/** Searches while the learner types. The address holds the query, so that a search can be opened again. */
export function SearchBox() {
  const { pathname, params } = useLocation()
  const query = pathname === '/search' ? (params.get('q') ?? '') : ''
  const [text, setText] = useState(query)
  const [shownQuery, setShownQuery] = useState(query)
  const timer = useRef<number>(undefined)

  // The address changed in another way, for example with the back button.
  if (query !== shownQuery) {
    setShownQuery(query)
    if (query !== text.trim()) setText(query)
  }

  function search(typed: string) {
    window.clearTimeout(timer.current)
    const q = typed.trim()
    if (q.length < MIN_LENGTH) return
    const location = new URL(window.location.href)
    const searching = location.pathname === '/search'
    if (searching && location.searchParams.get('q') === q) return
    const next = new URLSearchParams({ q })
    const ruleId = searching && location.searchParams.get('ruleId')
    if (ruleId) next.set('ruleId', ruleId)
    // One search is one step back, however many letters it took.
    navigate(`/search?${next}`, { replace: searching })
  }

  function type(typed: string) {
    setText(typed)
    window.clearTimeout(timer.current)
    const address = window.location.href
    timer.current = window.setTimeout(() => {
      // The learner may have opened a link in the meantime.
      if (window.location.href === address) search(typed)
    }, PAUSE_MS)
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    search(text)
  }

  return (
    <form role="search" onSubmit={submit}>
      <input
        type="search"
        aria-label="Search sentences, rules and words"
        placeholder="Search"
        maxLength={200}
        value={text}
        onChange={(e) => type(e.target.value)}
      />
    </form>
  )
}
