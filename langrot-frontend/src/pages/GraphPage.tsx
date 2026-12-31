import { useState } from 'react'
import { useLoad, type Graph, type GraphNode } from '../api'
import { GraphCanvas } from '../GraphCanvas'
import { Link, navigate, useLocation } from '../router'
import { ErrorMessage, Loading, useTitle } from '../ui'

/** The address holds the start (sentence or rule), the opened nodes and the switch. */
export default function GraphPage() {
  useTitle('Graph')
  const { params } = useLocation()
  const sentenceId = params.get('sentence')
  const ruleId = params.get('rule')
  const start = sentenceId ? `sentence-${sentenceId}` : `rule-${ruleId}`
  const opened = params.getAll('open')
  const hideBasic = params.get('basic') === 'hide'
  const [selected, setSelected] = useState(start)

  const query = new URLSearchParams(sentenceId ? { sentenceId } : { ruleId: ruleId ?? '' })
  opened.forEach((id) => query.append('open', id))
  if (hideBasic) query.set('hideBasic', 'true')
  const { data, error } = useLoad<Graph>(sentenceId || ruleId ? `/graph?${query}` : null)

  // Keep the picture while the next one loads.
  const [shown, setShown] = useState(data)
  if (data && data !== shown) setShown(data)
  const graph = data ?? shown

  function change(edit: (next: URLSearchParams) => void) {
    const next = new URLSearchParams(params)
    edit(next)
    navigate(`/graph?${next}`, { replace: true })
  }

  function select(id: string) {
    setSelected(id)
    if (id !== start && !opened.includes(id)) change((next) => next.append('open', id))
  }

  if (!sentenceId && !ruleId) {
    return (
      <>
        <h1>Graph</h1>
        <p>
          Open the graph from a sentence in one of your <Link href="/texts">texts</Link> or from a{' '}
          <Link href="/rules">rule</Link>.
        </p>
      </>
    )
  }
  if (!graph) return <Loading error={error} />

  const node = graph.nodes.find((n) => n.id === selected)
  const list = (title: string, type: GraphNode['type']) => {
    const nodes = graph.nodes.filter((n) => n.type === type)
    return (
      <section aria-label={title}>
        <h3>
          {title} ({nodes.length})
        </h3>
        <ul className="node-list">
          {nodes.map((n) => (
            <li key={n.id}>
              <button className={`node ${type.toLowerCase()}`} aria-pressed={n.id === selected} onClick={() => select(n.id)}>
                {n.label}
              </button>
            </li>
          ))}
        </ul>
      </section>
    )
  }

  return (
    <>
      <h1>Graph</h1>
      <p>Select a rule to add the sentences that use it. Select a sentence to add its rules.</p>
      <label className="switch">
        <input
          type="checkbox"
          checked={hideBasic}
          onChange={(e) => change((next) => (e.target.checked ? next.set('basic', 'hide') : next.delete('basic')))}
        />
        Hide basic rules
      </label>
      <ErrorMessage>{error}</ErrorMessage>
      <p role="status" className="warning">
        {graph.hidden > 0 && `${graph.hidden} more ${graph.hidden === 1 ? 'node is' : 'nodes are'} hidden. At most 50 are shown.`}
      </p>
      <div className="with-panel">
        <GraphCanvas graph={graph} selected={selected} onSelect={select} />
        <aside className="panel" aria-label="Details">
          {node && (
            <section aria-label="Selected">
              <h2>{node.type === 'RULE' ? 'Selected rule' : 'Selected sentence'}</h2>
              <p>{node.label}</p>
              {node.type === 'RULE' ? (
                <Link href={`/rules/${node.ruleId}`}>Open the rule page</Link>
              ) : (
                <Link href={`/texts/${node.textId}?sentence=${node.sentenceId}`}>Open the full text</Link>
              )}
            </section>
          )}
          {list('Rules', 'RULE')}
          {list('Sentences', 'SENTENCE')}
        </aside>
      </div>
    </>
  )
}
