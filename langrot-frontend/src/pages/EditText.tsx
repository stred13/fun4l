import { useState, type FormEvent } from 'react'
import { request, useAction, type TextDetail } from '../api'
import { ErrorMessage } from '../ui'
import { problemWith, TextFields } from './TextFields'

type Props = { text: TextDetail; onSaved: (text: TextDetail) => void; onCancel: () => void }

export function EditText({ text, onSaved, onCancel }: Props) {
  const [values, setValues] = useState({ content: text.content, note: text.note ?? '', source: text.source ?? '' })
  const { busy, error, run, setError } = useAction()
  const newContent = values.content !== text.content

  function save(event: FormEvent) {
    event.preventDefault()
    const problem = problemWith(values.content)
    if (problem) return setError(problem)
    const { note, source } = values
    void run(async () => {
      onSaved(await request<TextDetail>('PATCH', `/texts/${text.id}`, newContent ? values : { note, source }))
    })
  }

  return (
    <form className="panel" onSubmit={save} aria-label="Edit text">
      <TextFields values={values} onChange={setValues} />
      <p role="status" className="warning">
        {newContent &&
          (text.hasCorrections
            ? 'Warning: the text will be analyzed again, and your corrections on it will be lost.'
            : 'The text will be analyzed again.')}
      </p>
      <ErrorMessage>{error}</ErrorMessage>
      <div className="actions">
        <button className="primary" disabled={busy}>
          {newContent ? 'Save and analyze again' : 'Save'}
        </button>
        <button type="button" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}
