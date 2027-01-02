import { useState, type FormEvent } from 'react'
import { request, useAction, type Meaning, type Phrase, type PhraseKind } from '../api'
import { useLanguage } from '../language'
import { ErrorMessage } from '../ui'
import { KINDS, KIND_LABELS } from './PhraseMeanings'

const EMPTY: Meaning = { definition: '', example: '' }

type Props = {
  /** Without it, the form adds a new phrase. */
  phrase?: Phrase
  /** Fills in a new phrase, for example from a suggestion. */
  start?: { text: string; example: string }
  onSaved: (phrase: Phrase) => void
  onCancel?: () => void
}

/** Adds a phrase or edits the meanings of one. */
export function PhraseForm({ phrase, start, onSaved, onCancel }: Props) {
  const language = useLanguage()
  const [kind, setKind] = useState<PhraseKind>(start ? 'COLLOCATION' : language === 'de' ? 'SEPARABLE_VERB' : 'PHRASAL_VERB')
  const [text, setText] = useState(start?.text ?? '')
  const [meanings, setMeanings] = useState<Meaning[]>(phrase?.meanings ?? [{ ...EMPTY, example: start?.example ?? '' }])
  const [meaningVi, setMeaningVi] = useState(phrase?.meaningVi ?? '')
  const { busy, error, run, setError } = useAction()

  const change = (index: number, field: Partial<Meaning>) =>
    setMeanings(meanings.map((meaning, i) => (i === index ? { ...meaning, ...field } : meaning)))

  function save(event: FormEvent) {
    event.preventDefault()
    if (!phrase && !text.trim()) return setError('Write the phrase first.')
    if (meanings.some((m) => !m.definition.trim() || !m.example.trim())) {
      return setError('Every meaning needs a definition and an example sentence.')
    }
    void run(async () => {
      onSaved(
        phrase
          ? await request<Phrase>('PATCH', `/phrases/${phrase.id}`, { meanings, meaningVi })
          : await request<Phrase>('POST', '/phrases', { language, kind, text, meanings, meaningVi }),
      )
    })
  }

  return (
    <form onSubmit={save} aria-label={phrase ? 'Edit this phrase' : 'Add a phrase'}>
      {!phrase && (
        <div className="two-columns">
          <label>
            Phrase
            <input
              lang={language}
              maxLength={100}
              placeholder={KINDS[language].find((one) => one.kind === kind)?.example}
              value={text}
              onChange={(e) => setText(e.target.value)}
            />
          </label>
          <label>
            Kind
            <select value={kind} onChange={(e) => setKind(e.target.value as PhraseKind)}>
              {KINDS[language].map(({ kind }) => (
                <option key={kind} value={kind}>
                  {KIND_LABELS[kind]}
                </option>
              ))}
            </select>
          </label>
        </div>
      )}
      {meanings.map((meaning, i) => (
        <fieldset key={i} className="meaning-fields">
          <legend>{meanings.length > 1 ? `Meaning ${i + 1}` : 'Meaning'}</legend>
          <label>
            Definition
            <input
              lang="en"
              maxLength={500}
              value={meaning.definition}
              onChange={(e) => change(i, { definition: e.target.value })}
            />
          </label>
          <label>
            Example sentence
            <input lang={language} maxLength={500} value={meaning.example} onChange={(e) => change(i, { example: e.target.value })} />
          </label>
          {meanings.length > 1 && (
            <div className="actions">
              <button type="button" onClick={() => setMeanings(meanings.filter((_, other) => other !== i))}>
                Remove meaning {i + 1}
              </button>
            </div>
          )}
        </fieldset>
      ))}
      {meanings.length < 10 && (
        <button type="button" onClick={() => setMeanings([...meanings, EMPTY])}>
          Add another meaning
        </button>
      )}
      <label>
        Meaning in Vietnamese (optional)
        <input lang="vi" maxLength={500} value={meaningVi} onChange={(e) => setMeaningVi(e.target.value)} />
      </label>
      <ErrorMessage>{error}</ErrorMessage>
      <div className="actions">
        <button className="primary" disabled={busy}>
          {busy ? 'Saving…' : 'Save'}
        </button>
        {onCancel && (
          <button type="button" onClick={onCancel}>
            Cancel
          </button>
        )}
      </div>
    </form>
  )
}
