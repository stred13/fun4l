import type { Meaning, PhraseKind } from '../api'
import { useLanguage, type Language } from '../language'

export const KIND_LABELS: Record<PhraseKind, string> = {
  PHRASAL_VERB: 'Phrasal verb',
  SEPARABLE_VERB: 'Separable verb',
  VERB_PREPOSITION: 'Verb with a preposition',
  COLLOCATION: 'Collocation',
}

/** The kinds that a language has, with an example for the form and the name of many. */
export const KINDS: Record<Language, { kind: PhraseKind; example: string; many: string }[]> = {
  en: [
    { kind: 'PHRASAL_VERB', example: 'give up', many: 'Phrasal verbs' },
    { kind: 'COLLOCATION', example: 'make a decision', many: 'Collocations' },
  ],
  de: [
    { kind: 'SEPARABLE_VERB', example: 'aufstehen', many: 'Separable verbs' },
    { kind: 'VERB_PREPOSITION', example: 'sich freuen auf', many: 'Verbs with a preposition' },
    { kind: 'COLLOCATION', example: 'eine Entscheidung treffen', many: 'Collocations' },
  ],
}

/** 'Separable verbs, verbs with a preposition and collocations' */
export function kindsOf(language: Language) {
  const names = KINDS[language].map(({ many }, i) => (i === 0 ? many : many.toLowerCase()))
  return `${names.slice(0, -1).join(', ')} and ${names.at(-1)}`
}

type Props = { meanings: Meaning[]; meaningVi: string | null }

/** The definitions of a phrase, each with its example. */
export function PhraseMeanings({ meanings, meaningVi }: Props) {
  const language = useLanguage()
  return (
    <>
      {meaningVi && <p lang="vi">{meaningVi}</p>}
      <ol className="meanings">
        {meanings.map((meaning, i) => (
          <li key={i} lang="en">
            {meaning.definition}
            <br />
            <em lang={language}>{meaning.example}</em>
          </li>
        ))}
      </ol>
    </>
  )
}
