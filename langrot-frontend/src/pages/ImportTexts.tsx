import { useEffect, useRef, useState, type FormEvent } from 'react'
import { request, useAction, type Collection, type ImportResult, type Pending } from '../api'
import { LANGUAGES } from '../language'
import { Link } from '../router'
import { ErrorMessage } from '../ui'

const MAX_BYTES = 5 * 1024 * 1024

const DUPLICATES = [
  { value: 'SKIP', label: 'Skip it. Nothing that I already have changes.' },
  { value: 'UPDATE', label: 'Update its note and source. Empty ones keep the saved value.' },
  { value: 'ADD', label: 'Add it again as a new card.' },
]

const count = (n: number) => `${n.toLocaleString('en')} ${n === 1 ? 'card' : 'cards'}`

type Props = { collection: Collection; pending?: Pending; reloadPending: () => void; onChanged: () => void }

/** Imports a text file from Anki and shows how many texts still wait for their analysis. */
export function ImportTexts({ collection, pending, reloadPending, onChanged }: Props) {
  const collectionId = collection.id
  const [file, setFile] = useState<File>()
  const [duplicates, setDuplicates] = useState('SKIP')
  const [result, setResult] = useState<ImportResult>()
  const { busy, error, run, setError } = useAction()

  function start(event: FormEvent) {
    event.preventDefault()
    setResult(undefined)
    if (!file) return setError('Choose a file first.')
    if (file.size > MAX_BYTES) return setError('The file is too large. The limit is 5 MB.')
    const form = new FormData()
    form.set('file', file)
    form.set('duplicates', duplicates)
    form.set('collectionId', String(collectionId))
    void run(async () => {
      setResult(await request<ImportResult>('POST', '/texts/import', form))
      onChanged()
      reloadPending()
    })
  }

  return (
    <>
      <details className="panel">
        <summary>Import from Anki</summary>
        <form onSubmit={start} aria-label="Import from Anki">
          <ol>
            <li>
              In Anki, open <strong>File → Export</strong> and choose <strong>Notes in Plain Text (.txt)</strong>.
            </li>
            <li>
              Turn <strong>Include HTML and media references</strong> off. Turn <strong>Include deck name</strong> and{' '}
              <strong>Include tags</strong> on if you want them here.
            </li>
            <li>Choose the exported file below.</li>
          </ol>
          <p>
            The first field of a note becomes the text, the other fields the note, and the tags the source. Each deck
            becomes a collection. Without a deck name, the cards go into this collection.
          </p>
          <label>
            File
            <input type="file" accept=".txt,text/plain" onChange={(e) => setFile(e.target.files?.[0])} />
          </label>
          <fieldset>
            <legend>If I already have a card with the same text, in any {LANGUAGES[collection.language]} collection</legend>
            {DUPLICATES.map(({ value, label }) => (
              <label key={value} className="radio">
                <input
                  type="radio"
                  name="duplicates"
                  checked={duplicates === value}
                  onChange={() => setDuplicates(value)}
                />
                {label}
              </label>
            ))}
          </fieldset>
          <ErrorMessage>{error}</ErrorMessage>
          <button className="primary" disabled={busy}>
            {busy ? 'Importing…' : 'Import all'}
          </button>
        </form>
        <div role="status">{result && <Result result={result} collectionId={collectionId} />}</div>
      </details>
      <WaitingTexts state={pending} reload={reloadPending} onChanged={onChanged} />
    </>
  )
}

function Result({ result, collectionId }: { result: ImportResult; collectionId: number }) {
  const { added, updated, skipped, collections, problems } = result
  const elsewhere = collections.some(({ id }) => id !== collectionId)
  return (
    <>
      <p>
        <strong>Import finished:</strong> {count(added)} added, {updated.toLocaleString('en')} updated,{' '}
        {skipped.toLocaleString('en')} skipped.
      </p>
      {elsewhere && (
        <ul aria-label="Collections with new cards">
          {collections.map(({ id, name, added }) => (
            <li key={id}>
              <Link href={`/collections/${id}`}>{name}</Link>: {count(added)}
            </li>
          ))}
        </ul>
      )}
      {problems.length > 0 && (
        <>
          <p className="error">
            {problems.length === 1 ? '1 note was' : `${problems.length.toLocaleString('en')} notes were`} not imported:
          </p>
          <ul>
            {problems.map((problem) => (
              <li key={problem.line}>
                Line {problem.line}: {problem.message}
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  )
}

type WaitingProps = { state?: Pending; reload: () => void; onChanged: () => void }

function WaitingTexts({ state, reload, onChanged }: WaitingProps) {
  const analysis = useAction()
  const wasRunning = useRef(false)

  useEffect(() => {
    if (state?.running) {
      wasRunning.current = true
      const timer = window.setTimeout(reload, 1000)
      return () => window.clearTimeout(timer)
    }
    if (state && wasRunning.current) {
      wasRunning.current = false
      onChanged()
    }
  }, [state, reload, onChanged])

  if (!state || state.pending === 0) return <ErrorMessage>{analysis.error}</ErrorMessage>
  return (
    <div className="actions">
      {state.running ? (
        <p>Analyzing in the background: {count(state.pending)} left. You can leave this page.</p>
      ) : (
        <>
          <p>{count(state.pending)} not analyzed yet.</p>
          <button
            disabled={analysis.busy}
            onClick={() =>
              analysis.run(async () => {
                await request('POST', '/texts/pending/analyze')
                reload()
              })
            }
          >
            Analyze all
          </button>
        </>
      )}
      <ErrorMessage>{analysis.error}</ErrorMessage>
    </div>
  )
}
