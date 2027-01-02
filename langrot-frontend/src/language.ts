import { useEffect, useSyncExternalStore } from 'react'

export type Language = 'en' | 'de'

export const LANGUAGES: Record<Language, string> = { en: 'English', de: 'German' }

const KEY = 'language'
const CHANGED = 'learned-language-change'

/** The browser can forbid to store anything. The choice then only lasts until the page is closed. */
function stored(): Language {
  try {
    return localStorage.getItem(KEY) === 'de' ? 'de' : 'en'
  } catch {
    return 'en'
  }
}

// Each tab keeps its own choice. The last one counts for new tabs.
let chosen = stored()

export function chooseLanguage(language: Language) {
  if (language === chosen) return
  chosen = language
  try {
    localStorage.setItem(KEY, language)
  } catch {
    // See above.
  }
  window.dispatchEvent(new Event(CHANGED))
}

function subscribe(onChange: () => void) {
  window.addEventListener(CHANGED, onChange)
  return () => window.removeEventListener(CHANGED, onChange)
}

/** The language that I learn now. The app itself is always in English. */
export const useLanguage = () => useSyncExternalStore(subscribe, () => chosen)

/** A link can open something of the other language, for example a card. Then the switch follows. */
export function useLanguageOf(item?: { language: Language }) {
  const language = item?.language
  useEffect(() => {
    if (language) chooseLanguage(language)
  }, [language])
}

/** Asks the backend for a list in this language. Without a language, the backend takes English. */
export function inLanguage(path: string, language: Language) {
  return language === 'en' ? path : `${path}${path.includes('?') ? '&' : '?'}language=${language}`
}
