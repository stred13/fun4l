import { useEffect, useRef, useState, type FormEvent } from 'react'
import { request, useAction, type ImportResult, type Pending } from '../api'
import { ErrorMessage } from '../ui'

const MAX_BYTES = 5 * 1024 * 1024

const DUPLICATES = [
  { value: 'SKIP', label: 'Skip it. Nothing that I already have changes.' },
  { value: 'UPDATE', label: 'Update its note and source. Empty cells keep the saved value.' },
  { value: 'ADD', label: 'Add it again as a new text.' },
]

const count = (n: number) => `${n.toLocaleString('en')} ${n === 1 ? 'text' : 'texts'}`

type Props = { collectionId: number; pending?: Pending; reloadPending: () => void; onChanged: () => void }

/** Imports a CSV file and shows how many texts still wait for their analysis. */
export function ImportTexts({ collectionId, pending, reloadPending, onChanged }: Props) {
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
        <summary>Import a file</summary>
        <form onSubmit={start} aria-label="Import a file">
          <p>
            Choose a CSV or text file with three columns: text, note and source. The note and source may be empty. Your
            sentences may contain commas. Do not put a space after a comma between two columns.
          </p>
          <pre>{'text,note,source\nIf I had known, I would have come.,third conditional,a film'}</pre>
          <label>
            File
            <input type="file" accept=".csv,.txt,text/csv,text/plain" onChange={(e) => setFile(e.target.files?.[0])} />
          </label>
          <fieldset>
            <legend>If I already have a text, in any collection</legend>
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
        <div role="status">{result && <Result result={result} />}</div>
      </details>
      <WaitingTexts state={pending} reload={reloadPending} onChanged={onChanged} />
    </>
  )
}

function Result({ result }: { result: ImportResult }) {
  const { added, updated, skipped, problems } = result
  return (
    <>
      <p>
        <strong>Import finished:</strong> {count(added)} added, {updated.toLocaleString('en')} updated,{' '}
        {skipped.toLocaleString('en')} skipped.
      </p>
      {problems.length > 0 && (
        <>
          <p className="error">
            {problems.length === 1 ? '1 row was' : `${problems.length.toLocaleString('en')} rows were`} not imported:
          </p>
          <ul>
            {problems.map((problem) => (
              <li key={problem.row}>
                Row {problem.row}: {problem.message}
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
