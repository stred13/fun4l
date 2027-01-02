import { useState, type FormEvent } from 'react'
import { request, useAction, type Collection } from '../api'
import { useLanguage } from '../language'
import { ErrorMessage } from '../ui'

type Props = {
  /** Without it, the form adds a new collection. */
  collection?: Collection
  onSaved: (collection: Collection) => void
  onCancel?: () => void
}

/** Adds or renames a collection. */
export function CollectionForm({ collection, onSaved, onCancel }: Props) {
  const language = useLanguage()
  const [name, setName] = useState(collection?.name ?? '')
  const { busy, error, run, setError } = useAction()

  function save(event: FormEvent) {
    event.preventDefault()
    if (!name.trim()) return setError('Write a name first.')
    void run(async () => {
      onSaved(
        collection
          ? await request<Collection>('PATCH', `/collections/${collection.id}`, { name })
          : await request<Collection>('POST', '/collections', { name, language }),
      )
    })
  }

  return (
    <form className="panel" onSubmit={save} aria-label={collection ? 'Rename collection' : 'New collection'}>
      <label>
        {collection ? 'Name' : 'New collection'}
        <input maxLength={100} placeholder="Work emails" value={name} onChange={(e) => setName(e.target.value)} />
      </label>
      <ErrorMessage>{error}</ErrorMessage>
      <div className="actions">
        <button className="primary" disabled={busy}>
          {collection ? 'Save' : 'Create'}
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
