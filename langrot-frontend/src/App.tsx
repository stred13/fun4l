import { lazy, Suspense, type ReactNode } from 'react'
import { CollectionPage } from './pages/CollectionPage'
import { CollectionsPage } from './pages/CollectionsPage'
import { LibraryPage } from './pages/LibraryPage'
import { PhrasePage } from './pages/PhrasePage'
import { PhrasesPage } from './pages/PhrasesPage'
import { RulePage } from './pages/RulePage'
import { RulesPage } from './pages/RulesPage'
import { SearchPage } from './pages/SearchPage'
import { TextPage } from './pages/TextPage'
import { VocabularyPage } from './pages/VocabularyPage'
import { WordPage } from './pages/WordPage'
import { useLanguage, type Language } from './language'
import { LanguageSwitch } from './LanguageSwitch'
import { Link, useLocation } from './router'
import { SearchBox } from './SearchBox'
import { Loading } from './ui'

// The graph library is big, so it is only loaded with the graph.
const GraphPage = lazy(() => import('./pages/GraphPage'))

/** A list starts again when the language changes. The other pages have the language of their content. */
function screen(pathname: string, language: Language): ReactNode {
  const [, section, id] = pathname.split('/')
  if (section === 'collections' && id) return <CollectionPage key={id} id={id} />
  if (!section || section === 'collections' || (section === 'texts' && !id)) return <CollectionsPage key={language} />
  if (section === 'texts' && id) return <TextPage key={id} id={id} />
  if (section === 'rules') return id ? <RulePage key={id} id={id} /> : <RulesPage key={language} />
  if (section === 'vocabulary') return id ? <WordPage key={id} id={id} /> : <VocabularyPage key={language} />
  if (section === 'graph') {
    return (
      <Suspense fallback={<Loading />}>
        <GraphPage />
      </Suspense>
    )
  }
  if (section === 'phrases') return id ? <PhrasePage key={id} id={id} /> : <PhrasesPage key={language} />
  if (section === 'library') return <LibraryPage key={language} />
  if (section === 'search') return <SearchPage key={language} />
  return (
    <>
      <h1>Page not found</h1>
      <Link href="/">Go to your collections</Link>
    </>
  )
}

export function App() {
  const { pathname } = useLocation()
  const language = useLanguage()
  const first = pathname.split('/')[1]
  // The texts belong to the collections.
  const section = !first || first === 'texts' ? 'collections' : first
  const tab = (name: string, label: string) => (
    <Link href={'/' + name} aria-current={section === name ? 'page' : undefined}>
      {label}
    </Link>
  )
  return (
    <>
      <a className="skip" href="#main">
        Skip to content
      </a>
      <header className="top">
        <Link className="brand" href="/">
          Grammar Graph
        </Link>
        <nav aria-label="Main">
          {tab('collections', 'Collections')}
          {tab('library', 'Library')}
          {tab('rules', 'Rules')}
          {tab('phrases', 'Phrases')}
          {tab('graph', 'Graph')}
          {tab('vocabulary', 'Vocabulary')}
        </nav>
        <LanguageSwitch />
        <SearchBox />
      </header>
      <main id="main" tabIndex={-1}>
        {screen(pathname, language)}
      </main>
    </>
  )
}
