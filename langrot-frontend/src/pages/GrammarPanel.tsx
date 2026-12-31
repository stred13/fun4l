import { useState } from 'react'
import { request, useAction, type RuleTag, type Sentence } from '../api'
import { graphOf, Link } from '../router'
import { spansOf } from '../SentenceText'
import { ErrorMessage } from '../ui'
import { AddRule } from './AddRule'

type Props = {
  sentence: Sentence
  selectedRule?: string
  onSelectRule: (ruleId?: string) => void
  onChanged?: () => void
  /** The sentence is not saved, so it cannot be corrected, and a link would lose the text in the form. */
  preview?: boolean
}

/** The base forms of each match, for example "give up". */
function phrasesOf(sentence: Sentence, rule: RuleTag) {
  const lemmas = new Map(sentence.words.map((word) => [word.start, word.lemma]))
  return [...new Set(rule.matches.map((match) => match.flatMap((span) => lemmas.get(span.start) ?? []).join(' ')))]
}

/** The rules of one sentence. */
export function GrammarPanel({ sentence, selectedRule, onSelectRule, onChanged, preview = false }: Props) {
  const [adding, setAdding] = useState(false)
  const removal = useAction()

  const remove = (ruleId: string) =>
    removal.run(async () => {
      await request('DELETE', `/sentences/${sentence.id}/rules/${ruleId}`)
      if (ruleId === selectedRule) onSelectRule(undefined)
      onChanged?.()
    })

  return (
    <section aria-labelledby="grammar">
      <h2 id="grammar">Grammar in this sentence</h2>
      {sentence.rules.length === 0 ? (
        <p>No grammar rule was found in this sentence.</p>
      ) : (
        <>
          <p className="quiet small">Select a rule to highlight its words.</p>
          {!preview && (
            <p>
              <Link href={`/graph?sentence=${sentence.id}`}>Show in the graph</Link>
            </p>
          )}
          <ul className="rules">
            {sentence.rules.map((rule) => {
              const selected = rule.ruleId === selectedRule
              const words = spansOf(rule).map((span) => sentence.text.slice(span.start, span.end))
              return (
                <li key={rule.ruleId}>
                  <button
                    className="choice"
                    aria-pressed={selected}
                    onClick={() => onSelectRule(selected ? undefined : rule.ruleId)}
                  >
                    <strong>{rule.name}</strong>
                    <span className="small">{rule.structure}</span>
                  </button>
                  {!preview && (
                    <p className="tag-row small">
                      <span className="quiet">{rule.origin === 'AUTO' ? 'Found by the app' : 'Added by you'}</span>
                      <button
                        aria-label={`Remove ${rule.name}`}
                        disabled={removal.busy}
                        onClick={() => remove(rule.ruleId)}
                      >
                        Remove
                      </button>
                    </p>
                  )}
                  {selected && !preview && (
                    <p className="small">
                      <Link href={`/rules/${rule.ruleId}`}>Read about this rule</Link>
                    </p>
                  )}
                  {selected &&
                    !preview &&
                    rule.ruleId === 'phrasal-verb' &&
                    phrasesOf(sentence, rule).map((phrase) => (
                      <p key={phrase} className="small">
                        <Link href={graphOf(phrase)}>Show “{phrase}” in the graph</Link>
                      </p>
                    ))}
                  {selected && (
                    <p className="small">
                      {words.length > 0 ? `Matching words: ${words.join(', ')}` : 'No words are marked for this rule.'}
                    </p>
                  )}
                </li>
              )
            })}
          </ul>
        </>
      )}
      <ErrorMessage>{removal.error}</ErrorMessage>
      {preview ? null : adding ? (
        <AddRule
          sentence={sentence}
          onCancel={() => setAdding(false)}
          onAdded={(ruleId) => {
            setAdding(false)
            onSelectRule(ruleId)
            onChanged?.()
          }}
        />
      ) : (
        <div className="actions">
          <button onClick={() => setAdding(true)}>Add a missing rule</button>
        </div>
      )}
    </section>
  )
}
