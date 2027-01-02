import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type RuleSummary, type Sentence, type Span } from '../api'
import { inLanguage, useLanguage } from '../language'
import { RuleOptions } from '../RuleOptions'
import { ErrorMessage, Loading } from '../ui'

type Props = { sentence: Sentence; onAdded: (ruleId: string) => void; onCancel: () => void }

/** Adds a rule from the catalog that the app did not find. */
export function AddRule({ sentence, onAdded, onCancel }: Props) {
  const catalog = useLoad<RuleSummary[]>(inLanguage('/rules', useLanguage()))
  const [ruleId, setRuleId] = useState('')
  const [words, setWords] = useState<Span[]>([])
  const { busy, error, run, setError } = useAction()

  if (!catalog.data) return <Loading error={catalog.error} />
  const missing = catalog.data.filter((rule) => !sentence.rules.some((tag) => tag.ruleId === rule.id))

  function toggle(word: Span) {
    setWords(words.some((w) => w.start === word.start) ? words.filter((w) => w.start !== word.start) : [...words, word])
  }

  function add(event: FormEvent) {
    event.preventDefault()
    if (!ruleId) return setError('Choose a rule first.')
    const match = words.map(({ start, end }) => ({ start, end })).sort((a, b) => a.start - b.start)
    void run(async () => {
      await request('POST', `/sentences/${sentence.id}/rules`, { ruleId, matches: match.length > 0 ? [match] : [] })
      onAdded(ruleId)
    })
  }

  return (
    <form onSubmit={add} aria-label="Add a rule">
      <label>
        Rule
        <select autoFocus value={ruleId} onChange={(e) => setRuleId(e.target.value)}>
          <option value="">Choose a rule</option>
          <RuleOptions rules={missing} />
        </select>
      </label>
      <fieldset>
        <legend>Words to highlight (optional)</legend>
        {sentence.words.map((word) => (
          <label key={word.start} className="word-choice">
            <input
              type="checkbox"
              checked={words.some((w) => w.start === word.start)}
              onChange={() => toggle(word)}
            />
            {word.form}
          </label>
        ))}
      </fieldset>
      <ErrorMessage>{error}</ErrorMessage>
      <div className="actions">
        <button className="primary" disabled={busy}>
          Add rule
        </button>
        <button type="button" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}
