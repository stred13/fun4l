import { useState, type FormEvent } from 'react'
import { request, useAction, useLoad, type Page, type RuleDetail, type RuleExample } from '../api'
import { useLanguageOf } from '../language'
import { Link, useLocation } from '../router'
import { Pager } from '../Pager'
import { SentenceText, spansOf } from '../SentenceText'
import { ErrorMessage, Loading, pageFrom, useTitle } from '../ui'

export function RulePage({ id }: { id: string }) {
  const { data: rule, error, setData } = useLoad<RuleDetail>(`/rules/${id}`)
  const [editing, setEditing] = useState(false)
  useTitle(rule?.name ?? 'Rule')
  useLanguageOf(rule)
  if (!rule) return <Loading error={error} />
  return (
    <>
      <Link href="/rules">← All rules</Link>
      <h1>{rule.name}</h1>
      <p className="quiet">{[rule.category, rule.subcategory].filter(Boolean).join(' › ')}</p>
      <p>
        <strong>Structure:</strong> {rule.structure} <span className="badge">{rule.level}</span>
      </p>
      <p>
        <Link href={`/graph?rule=${id}`}>Show in the graph</Link>
      </p>
      <div className="panel">
        {editing ? (
          <EditExplanations
            rule={rule}
            onCancel={() => setEditing(false)}
            onSaved={(saved) => {
              setData(saved)
              setEditing(false)
            }}
          />
        ) : (
          <>
            <div className="two-columns">
              <section aria-label="Explanation in English" lang="en">
                <h2>English</h2>
                <p className="multiline">{rule.explanationEn}</p>
              </section>
              <section aria-label="Explanation in Vietnamese" lang="vi">
                <h2>Tiếng Việt</h2>
                <p className="multiline">{rule.explanationVi}</p>
              </section>
            </div>
            <div className="actions">
              <button onClick={() => setEditing(true)}>Edit explanations</button>
            </div>
          </>
        )}
      </div>
      <Examples ruleId={id} />
    </>
  )
}

type EditProps = { rule: RuleDetail; onSaved: (rule: RuleDetail) => void; onCancel: () => void }

function EditExplanations({ rule, onSaved, onCancel }: EditProps) {
  const [explanationEn, setEnglish] = useState(rule.explanationEn)
  const [explanationVi, setVietnamese] = useState(rule.explanationVi)
  const { busy, error, run, setError } = useAction()

  function save(event: FormEvent) {
    event.preventDefault()
    if (!explanationEn.trim() || !explanationVi.trim()) return setError('Both explanations need some text.')
    void run(async () => {
      onSaved(await request<RuleDetail>('PATCH', `/rules/${rule.id}`, { explanationEn, explanationVi }))
    })
  }

  return (
    <form onSubmit={save} aria-label="Edit explanations">
      <div className="two-columns">
        <label>
          English
          <textarea autoFocus lang="en" rows={7} value={explanationEn} onChange={(e) => setEnglish(e.target.value)} />
        </label>
        <label>
          Tiếng Việt
          <textarea lang="vi" rows={7} value={explanationVi} onChange={(e) => setVietnamese(e.target.value)} />
        </label>
      </div>
      <ErrorMessage>{error}</ErrorMessage>
      <div className="actions">
        <button className="primary" disabled={busy}>
          Save
        </button>
        <button type="button" onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  )
}

function Examples({ ruleId }: { ruleId: string }) {
  const page = pageFrom(useLocation().params)
  const { data, error } = useLoad<Page<RuleExample>>(`/rules/${ruleId}/sentences?page=${page}`)
  return (
    <section aria-labelledby="examples">
      <h2 id="examples">My examples{data && ` (${data.totalItems})`}</h2>
      {!data && <Loading error={error} />}
      {data?.totalItems === 0 && <p>None of your sentences uses this rule yet.</p>}
      <ul className="cards">
        {data?.items.map((example) => (
          <li key={example.sentenceId}>
            <p className="example">
              <SentenceText text={example.text} highlights={spansOf(example)} />
            </p>
            {example.note && <p className="note">{example.note}</p>}
            <Link
              className="small"
              href={`/texts/${example.textId}?sentence=${example.sentenceId}`}
              aria-label={`Open the card of: ${example.text}`}
            >
              Open the card
            </Link>
          </li>
        ))}
      </ul>
      {data && <Pager page={page} totalPages={data.totalPages} href={(p) => `/rules/${ruleId}?page=${p}`} />}
    </section>
  )
}
