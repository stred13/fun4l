import type { Meaning, PhraseKind } from '../api'

export const KIND_LABELS: Record<PhraseKind, string> = { PHRASAL_VERB: 'Phrasal verb', COLLOCATION: 'Collocation' }

type Props = { meanings: Meaning[]; meaningVi: string | null }

/** The definitions of a phrase, each with its example. */
export function PhraseMeanings({ meanings, meaningVi }: Props) {
  return (
    <>
      {meaningVi && <p lang="vi">{meaningVi}</p>}
      <ol className="meanings">
        {meanings.map((meaning, i) => (
          <li key={i} lang="en">
            {meaning.definition}
            <br />
            <em>{meaning.example}</em>
          </li>
        ))}
      </ol>
    </>
  )
}
