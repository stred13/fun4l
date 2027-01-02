import { useState } from 'react'
import { request, useAction, useLoad, type Collection, type Page, type Pending, type TextSummary } from '../api'
import { inLanguage, useLanguageOf } from '../language'
import { Link, navigate, useLocation } from '../router'
import { Pager } from '../Pager'
import { ErrorMessage, formatDate, Loading, pageFrom, StatusNote, useTitle } from '../ui'
import { AddText } from './AddText'
import { CollectionForm } from './CollectionForm'
import { ImportTexts } from './ImportTexts'

/** The texts of one collection. New texts go into it. */
export function CollectionPage({ id }: { id: string }) {
  const { data: collection, error, setData } = useLoad<Collection>(`/collections/${id}`)
  useTitle(collection?.name ?? 'Collection')
  useLanguageOf(collection)
  return (
    <>
      <Link href="/">← All collections</Link>
      {collection ? <Texts collection={collection} onRenamed={setData} /> : <Loading error={error} />}
    </>
  )
}

function Texts({ collection, onRenamed }: { collection: Collection; onRenamed: (collection: Collection) => void }) {
  const page = pageFrom(useLocation().params)
  const { data, error, reload } = useLoad<Page<TextSummary>>(`/texts?collectionId=${collection.id}&page=${page}`)
  const pending = useLoad<Pending>(inLanguage('/texts/pending', collection.language))
  const [changing, setChanging] = useState<'name' | 'delete'>()
  return (
    <>
      <h1>{collection.name}</h1>
      <div className="actions">
        <button onClick={() => setChanging('name')}>Rename</button>
        {!collection.isDefault && <button onClick={() => setChanging('delete')}>Delete collection</button>}
      </div>
      {changing === 'name' && (
        <CollectionForm
          collection={collection}
          onCancel={() => setChanging(undefined)}
          onSaved={(saved) => {
            onRenamed(saved)
            setChanging(undefined)
          }}
        />
      )}
      {changing === 'delete' && data && (
        <DeleteCollection collection={collection} texts={data.totalItems} onCancel={() => setChanging(undefined)} />
      )}
      <AddText
        collection={collection}
        onSavedParts={() => {
          reload()
          pending.reload()
        }}
      />
      <ImportTexts
        collection={collection}
        pending={pending.data}
        reloadPending={pending.reload}
        onChanged={reload}
      />
      <section aria-labelledby="texts">
        <h2 id="texts">Cards{data && ` (${data.totalItems.toLocaleString('en')})`}</h2>
        {!data && <Loading error={error} />}
        {data?.totalItems === 0 && <p>This collection has no cards yet. Add the first one above.</p>}
        <ul className="cards">
          {data?.items.map((text) => (
            <li key={text.id}>
              <Link href={`/texts/${text.id}`} className="clamp">
                {text.content}
              </Link>
              {text.note && <p className="note">{text.note}</p>}
              <p className="quiet small">
                {formatDate(text.createdAt)}
                {text.source && ` · ${text.source}`} <StatusNote status={text.status} />
              </p>
            </li>
          ))}
        </ul>
        {data && (
          <Pager page={page} totalPages={data.totalPages} href={(p) => `/collections/${collection.id}?page=${p}`} />
        )}
      </section>
    </>
  )
}

type DeleteProps = { collection: Collection; texts: number; onCancel: () => void }

/** Asks what to do with the texts, if there are any. */
function DeleteCollection({ collection, texts, onCancel }: DeleteProps) {
  const { busy, error, run } = useAction()
  const count = texts === 1 ? '1 card' : `${texts.toLocaleString('en')} cards`

  const remove = (choice: 'MOVE' | 'DELETE') =>
    run(async () => {
      await request('DELETE', `/collections/${collection.id}?texts=${choice}`)
      navigate('/', { replace: true })
    })

  function removeWithTexts() {
    if (window.confirm(`Delete ${count} with all sentences and corrections? You cannot undo this.`)) void remove('DELETE')
  }

  return (
    <section className="panel" aria-labelledby="delete-collection">
      <h2 id="delete-collection">Delete “{collection.name}”?</h2>
      {texts > 0 ? <p>It has {count}. What should happen to {texts === 1 ? 'it' : 'them'}?</p> : <p>It has no cards.</p>}
      <div className="actions">
        <button disabled={busy} onClick={() => remove('MOVE')}>
          {texts > 0 ? 'Keep the cards in the default collection' : 'Delete'}
        </button>
        {texts > 0 && (
          <button disabled={busy} onClick={removeWithTexts}>
            Delete the cards too
          </button>
        )}
        <button disabled={busy} onClick={onCancel}>
          Cancel
        </button>
      </div>
      <ErrorMessage>{error}</ErrorMessage>
    </section>
  )
}
