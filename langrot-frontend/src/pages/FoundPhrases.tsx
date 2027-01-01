import type { FoundPhrase } from '../api'
import { Link } from '../router'
import { KIND_LABELS, PhraseMeanings } from './PhraseMeanings'

type Props = {
  phrases: FoundPhrase[]
  selected?: number
  onSelect: (phraseId?: number) => void
  /** The text is not saved, so a link would lose the text in the form. */
  preview?: boolean
}

/** The known phrasal verbs and collocations of one sentence. */
export function FoundPhrases({ phrases, selected, onSelect, preview = false }: Props) {
  return (
    <section aria-labelledby="phrases">
      <h2 id="phrases">Phrasal verbs and collocations</h2>
      {phrases.length === 0 && <p>No known phrase was found in this sentence.</p>}
      {phrases.length > 0 && (
        <ul className="rules">
          {phrases.map((phrase) => {
            const open = phrase.id === selected
            return (
              <li key={phrase.id}>
                <button className="choice" aria-pressed={open} onClick={() => onSelect(open ? undefined : phrase.id)}>
                  <strong lang="en">{phrase.text}</strong>
                  <span className="small">{KIND_LABELS[phrase.kind]}</span>
                </button>
                {open && (
                  <div className="small">
                    <PhraseMeanings meanings={phrase.meanings} meaningVi={phrase.meaningVi} />
                    {!preview && <Link href={`/phrases/${phrase.id}`}>Open the page of this phrase</Link>}
                  </div>
                )}
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}
