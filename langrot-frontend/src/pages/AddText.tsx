import { useState, type ChangeEvent, type FormEvent } from 'react'
import { request, useAction, type Collection, type PdfText, type TextDetail, type TextPreview } from '../api'
import { navigate } from '../router'
import { ErrorMessage } from '../ui'
import { PreviewSentences } from './PreviewSentences'
import { MAX_LENGTH, problemWith, TextFields } from './TextFields'

const MAX_PDF_LENGTH = 500_000
const MAX_PDF_BYTES = 20 * 1024 * 1024
const EMPTY = { content: '', note: '', source: '' }

/** The start of a long text, up to the end of a sentence. */
function firstPart(content: string) {
  if (content.length <= MAX_LENGTH) return content
  const start = content.slice(0, MAX_LENGTH)
  const end = Math.max(...['\n', '. ', '? ', '! '].map((mark) => start.lastIndexOf(mark)))
  return end > 0 ? start.slice(0, end + 1) : start
}

/** A form for a text that is typed, pasted or read from a PDF file. */
export function AddText({ collection, onSavedParts }: { collection: Collection; onSavedParts: () => void }) {
  const { id: collectionId, language } = collection
  const [values, setValues] = useState(EMPTY)
  const [pdf, setPdf] = useState<{ name: string; pages: number }>()
  const [savedParts, setSavedParts] = useState<number>()
  const [analyzed, setAnalyzed] = useState<{ content: string; length: number; preview: TextPreview }>()
  const [action, setAction] = useState<'read' | 'analyze' | 'save'>()
  const { busy, error, run, setError } = useAction()
  const maxLength = pdf ? MAX_PDF_LENGTH : MAX_LENGTH
  const isLong = pdf !== undefined && values.content.length > MAX_LENGTH
  // A result for an older version of the text would be misleading.
  const result = analyzed?.content === values.content ? analyzed : undefined

  function start(name: typeof action, work: () => Promise<void>) {
    setAction(name)
    setSavedParts(undefined)
    void run(work)
  }

  function readPdf(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    // The same file can be chosen again.
    event.target.value = ''
    if (!file) return
    if (file.size > MAX_PDF_BYTES) return setError('The file is too large. The limit is 20 MB.')
    if (values.content.trim() && !window.confirm('Replace the text in the form with the text of the PDF?')) return
    const form = new FormData()
    form.set('file', file)
    start('read', async () => {
      const { text, pages } = await request<PdfText>('POST', '/texts/read-pdf', form)
      setValues((current) => ({
        ...current,
        content: text,
        // The name of an earlier file does not fit any more.
        source: current.source.trim() && current.source !== pdf?.name ? current.source : file.name,
      }))
      setPdf({ name: file.name, pages })
    })
  }

  function analyze() {
    const { content } = values
    const problem = problemWith(content, maxLength)
    if (problem) return setError(problem)
    const part = firstPart(content)
    start('analyze', async () => {
      const preview = await request<TextPreview>('POST', '/texts/preview', { content: part, language })
      setAnalyzed({ content, length: part.length, preview })
    })
  }

  function save(event: FormEvent) {
    event.preventDefault()
    const problem = problemWith(values.content, maxLength)
    if (problem) return setError(problem)
    start('save', async () => {
      if (isLong) {
        const { parts } = await request<{ parts: number }>('POST', '/texts/parts', { ...values, collectionId })
        setValues(EMPTY)
        setPdf(undefined)
        setSavedParts(parts)
        onSavedParts()
      } else {
        const text = await request<TextDetail>('POST', '/texts', { ...values, collectionId })
        navigate(`/texts/${text.id}`)
      }
    })
  }

  return (
    <>
      <form className="panel" onSubmit={save} aria-labelledby="add-text">
        <h2 id="add-text">Add card</h2>
        <label>
          Read a PDF file (optional)
          <input type="file" accept=".pdf,application/pdf" onChange={readPdf} disabled={busy} />
        </label>
        <p role="status">
          {busy && action === 'read' && 'Reading the PDF…'}
          {!busy && pdf && (
            <>
              Read {pdf.pages.toLocaleString('en')} {pdf.pages === 1 ? 'page' : 'pages'} of {pdf.name}. Check the text and
              remove what you do not need. It is not saved yet.
              {isLong && ' It is long, so “Save” splits it into several cards.'}
            </>
          )}
          {savedParts !== undefined && `Saved as ${savedParts} ${savedParts === 1 ? 'card' : 'cards'}.`}
        </p>
        <TextFields values={values} onChange={setValues} maxLength={maxLength} />
        <ErrorMessage>{error}</ErrorMessage>
        <div className="actions">
          <button type="button" onClick={analyze} disabled={busy}>
            {busy && action === 'analyze' ? 'Analyzing…' : 'Analyze'}
          </button>
          <button className="primary" disabled={busy}>
            {busy && action === 'save' ? 'Saving…' : 'Save'}
          </button>
        </div>
        <p className="quiet small">“Analyze” only shows the grammar. “Save” analyzes the text and keeps it as a card.</p>
      </form>
      {result && result.length < result.content.length && (
        <p>This is the analysis of the first {result.length.toLocaleString('en')} characters.</p>
      )}
      {result && <PreviewSentences key={result.content} preview={result.preview} />}
    </>
  )
}
