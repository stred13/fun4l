import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Collection, type TextDetail } from '../api'
import { inLanguage } from '../language'
import { ErrorMessage } from '../ui'
import { problemWith, TextFields } from './TextFields'

type Props = { text: TextDetail; onSaved: (text: TextDetail) => void; onCancel: () => void }

export function EditText({ text, onSaved, onCancel }: Props) {
  const [values, setValues] = useState({ content: text.content, note: text.note ?? '', source: text.source ?? '' })
  const [collectionId, setCollectionId] = useState(text.collection.id)
  const collections = useLoad<Collection[]>(inLanguage('/collections', text.language))
  const { busy, error, run, setError } = useAction()
  const newContent = values.content !== text.content

  function save(event: FormEvent) {
    event.preventDefault()
    const problem = problemWith(values.content)
    if (problem) return setError(problem)
    const { note, source } = values
    const moved = collectionId === text.collection.id ? {} : { collectionId }
    void run(async () => {
      onSaved(await request<TextDetail>('PATCH', `/texts/${text.id}`, { ...(newContent ? values : { note, source }), ...moved }))
    })
  }

  return (
    <form className="panel" onSubmit={save} aria-label="Edit card">
      <TextFields values={values} onChange={setValues} />
      <label>
        Collection
        <select value={collectionId} onChange={(e) => setCollectionId(Number(e.target.value))}>
          {(collections.data ?? [text.collection]).map((collection) => (
            <option key={collection.id} value={collection.id}>
              {collection.name}
            </option>
          ))}
        </select>
      </label>
      <p role="status" className="warning">
        {newContent &&
          (text.hasCorrections
            ? 'Warning: the text will be analyzed again, and your corrections on it will be lost.'
            : 'The text will be analyzed again.')}
      </p>
      <ErrorMessage>{error ?? collections.error}</ErrorMessage>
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
