import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Page, type TextDetail, type TextPreview, type TextSummary } from '../api'
import { Link, navigate, useLocation } from '../router'
import { ErrorMessage, formatDate, Loading, pageFrom, Pager, StatusNote, useTitle } from '../ui'
import { ImportTexts } from './ImportTexts'
import { PreviewSentences } from './PreviewSentences'
import { problemWith, TextFields } from './TextFields'

export function TextsPage() {
  useTitle('Texts')
  const page = pageFrom(useLocation().params)
  const { data, error, reload } = useLoad<Page<TextSummary>>(`/texts?page=${page}`)
  return (
    <>
      <h1>Texts</h1>
      <AddText />
      <ImportTexts onChanged={reload} />
      <section aria-labelledby="your-texts">
        <h2 id="your-texts">Your texts</h2>
        {!data && <Loading error={error} />}
        {data?.totalItems === 0 && <p>You have no texts yet. Add the first one above.</p>}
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
        {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/texts?page=${p}`} />}
      </section>
    </>
  )
}

function AddText() {
  const [values, setValues] = useState({ content: '', note: '', source: '' })
  const [analyzed, setAnalyzed] = useState<{ content: string; preview: TextPreview }>()
  const [action, setAction] = useState<'analyze' | 'save'>()
  const { busy, error, run, setError } = useAction()
  // A result for an older version of the text would be misleading.
  const preview = analyzed?.content === values.content ? analyzed.preview : undefined

  function analyze() {
    const { content } = values
    const problem = problemWith(content)
    if (problem) return setError(problem)
    setAction('analyze')
    void run(async () => {
      setAnalyzed({ content, preview: await request<TextPreview>('POST', '/texts/preview', { content }) })
    })
  }

  function save(event: FormEvent) {
    event.preventDefault()
    const problem = problemWith(values.content)
    if (problem) return setError(problem)
    setAction('save')
    void run(async () => {
      const text = await request<TextDetail>('POST', '/texts', values)
      navigate(`/texts/${text.id}`)
    })
  }

  return (
    <>
      <form className="panel" onSubmit={save} aria-labelledby="add-text">
        <h2 id="add-text">Add text</h2>
        <TextFields values={values} onChange={setValues} />
        <ErrorMessage>{error}</ErrorMessage>
        <div className="actions">
          <button type="button" onClick={analyze} disabled={busy}>
            {busy && action === 'analyze' ? 'Analyzing…' : 'Analyze'}
          </button>
          <button className="primary" disabled={busy}>
            {busy && action === 'save' ? 'Saving…' : 'Save'}
          </button>
        </div>
        <p className="quiet small">“Analyze” only shows the grammar. “Save” analyzes the text and keeps it.</p>
      </form>
      {preview && <PreviewSentences key={analyzed?.content} preview={preview} />}
    </>
  )
}
