import { request, useAction, useLoad, type TextDetail } from '../api'
import { Link } from '../router'
import { ErrorMessage, formatDate, Loading, StatusNote, useTitle } from '../ui'

export function TextPage({ id }: { id: string }) {
  useTitle('Text')
  const { data: text, error, setData } = useLoad<TextDetail>(`/texts/${id}`)
  const analysis = useAction()

  if (!text) return <Loading error={error} />

  const analyzeAgain = () =>
    analysis.run(async () => setData(await request<TextDetail>('POST', `/texts/${id}/analyze`)))

  return (
    <>
      <Link href="/texts">← All texts</Link>
      <h1>Text</h1>
      <p className="quiet">
        Added {formatDate(text.createdAt)}
        {text.source && ` · ${text.source}`} <StatusNote status={text.status} />
      </p>
      {text.note && <p className="note">{text.note}</p>}
      <div className="actions">
        <button onClick={analyzeAgain} disabled={analysis.busy}>
          {analysis.busy ? 'Analyzing…' : 'Analyze again'}
        </button>
      </div>
      <ErrorMessage>{analysis.error}</ErrorMessage>
      {text.sentences.length > 0 ? (
        <ol className="sentences">
          {text.sentences.map((sentence) => (
            <li key={sentence.id}>
              <p lang="en">{sentence.text}</p>
            </li>
          ))}
        </ol>
      ) : (
        <>
          {text.status === 'PENDING' && (
            <p>The text is saved, but the analyzer was not available. Press “Analyze again” to try once more.</p>
          )}
          <p className="plain-text">{text.content}</p>
        </>
      )}
    </>
  )
}
