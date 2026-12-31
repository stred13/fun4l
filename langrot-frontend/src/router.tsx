import { useSyncExternalStore, type AnchorHTMLAttributes, type MouseEvent } from 'react'

const CHANGED = 'locationchange'

export function navigate(to: string, { replace = false } = {}) {
  window.history[replace ? 'replaceState' : 'pushState'](null, '', to)
  window.dispatchEvent(new Event(CHANGED))
  if (!replace) window.scrollTo(0, 0)
}

function subscribe(onChange: () => void) {
  window.addEventListener(CHANGED, onChange)
  window.addEventListener('popstate', onChange)
  return () => {
    window.removeEventListener(CHANGED, onChange)
    window.removeEventListener('popstate', onChange)
  }
}

export function useLocation() {
  const url = useSyncExternalStore(subscribe, () => window.location.pathname + window.location.search)
  const { pathname, searchParams } = new URL(url, window.location.origin)
  return { pathname, params: searchParams }
}

/** The address of the graph for a word or phrase. */
export const graphOf = (words: string) => `/graph?${new URLSearchParams({ words: words.trim() })}`

export function Link({ href, ...rest }: AnchorHTMLAttributes<HTMLAnchorElement> & { href: string }) {
  function follow(event: MouseEvent) {
    // Let the browser open new tabs and windows.
    if (event.button !== 0 || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return
    event.preventDefault()
    navigate(href)
  }
  return <a href={href} onClick={follow} {...rest} />
}
