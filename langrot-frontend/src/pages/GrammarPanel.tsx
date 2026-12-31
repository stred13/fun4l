import type { Sentence } from '../api'
import { spansOf } from '../SentenceText'

type Props = { sentence: Sentence; selectedRule?: string; onSelectRule: (ruleId?: string) => void }

/** The rules of one sentence. */
export function GrammarPanel({ sentence, selectedRule, onSelectRule }: Props) {
  return (
    <section aria-labelledby="grammar">
      <h2 id="grammar">Grammar in this sentence</h2>
      {sentence.rules.length === 0 ? (
        <p>No grammar rule was found in this sentence.</p>
      ) : (
        <>
          <p className="quiet small">Select a rule to highlight its words.</p>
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
    </section>
  )
}
