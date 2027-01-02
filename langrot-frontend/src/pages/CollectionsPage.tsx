import { useLoad, type Collection } from '../api'
import { inLanguage, useLanguage } from '../language'
import { Link, navigate } from '../router'
import { Loading, useTitle } from '../ui'
import { CollectionForm } from './CollectionForm'

/** The front page. */
export function CollectionsPage() {
  useTitle('Collections')
  const language = useLanguage()
  const { data, error } = useLoad<Collection[]>(inLanguage('/collections', language))
  return (
    <>
      <h1>Collections</h1>
      <p>Open a collection to read its cards or add new ones.</p>
      {!data && <Loading error={error} />}
      <ul className="cards collections">
        {data?.map((collection) => (
          <li key={collection.id}>
            <Link href={`/collections/${collection.id}`}>{collection.name}</Link>
            <p className="quiet small">
              {collection.texts.toLocaleString('en')} {collection.texts === 1 ? 'card' : 'cards'}
              {collection.isDefault && ' · New cards go here if you choose no other collection'}
            </p>
          </li>
        ))}
      </ul>
      <section>
        <CollectionForm onSaved={(collection) => navigate(`/collections/${collection.id}`)} />
      </section>
    </>
  )
}
