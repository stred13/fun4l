import { chooseLanguage, LANGUAGES, useLanguage, type Language } from './language'
import { navigate, useLocation } from './router'

/** Where the switch leads. A list exists in both languages, but a card or a rule only in one. */
function pageInOtherLanguage(pathname: string, params: URLSearchParams) {
  const [, section, id] = pathname.split('/')
  if (id || params.has('sentence') || params.has('rule')) return '/'
  // The other filters, such as a rule, belong to one language.
  return section === 'search' ? `/search?${new URLSearchParams({ q: params.get('q') ?? '' })}` : pathname
}

export function LanguageSwitch() {
  const language = useLanguage()
  const { pathname, params } = useLocation()

  function change(next: Language) {
    if (next === language) return
    chooseLanguage(next)
    navigate(pageInOtherLanguage(pathname, params))
  }

  return (
    <div className="language" role="group" aria-label="Language to learn">
      {(Object.keys(LANGUAGES) as Language[]).map((code) => (
        <button key={code} aria-pressed={code === language} onClick={() => change(code)}>
          {LANGUAGES[code]}
        </button>
      ))}
    </div>
  )
}
