import { useState, type FormEvent } from 'react'
import { useLoad, type Graph, type GraphNode } from '../api'
import { GraphCanvas } from '../GraphCanvas'
import { graphOf, Link, navigate, useLocation } from '../router'
import { SentenceText } from '../SentenceText'
import { ErrorMessage, Loading, useTitle } from '../ui'

const TITLES = { RULE: 'Selected rule', SENTENCE: 'Selected sentence', WORD: 'Selected word or phrase' }

/** The address holds the start (a sentence, a rule or words), the opened nodes and the switch. */
export default function GraphPage() {
  useTitle('Graph')
  const { params } = useLocation()
  const sentenceId = params.get('sentence')
  const ruleId = params.get('rule')
  const words = params.get('words')
  const start: Record<string, string> | null = sentenceId ? { sentenceId } : ruleId ? { ruleId } : words ? { words } : null
  const opened = params.getAll('open')
  const hideBasic = params.get('basic') === 'hide'
  const [selected, setSelected] = useState<string>()

  const query = new URLSearchParams(start ?? {})
  opened.forEach((id) => query.append('open', id))
  if (hideBasic) query.set('hideBasic', 'true')
  const { data, error } = useLoad<Graph>(start ? `/graph?${query}` : null)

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
    if (id !== graph?.nodes[0]?.id && !opened.includes(id)) change((next) => next.append('open', id))
  }

  const heading = (
    <>
      <h1>Graph</h1>
      <WordForm key={words} words={words ?? ''} onSubmit={() => setSelected(undefined)} />
    </>
  )
  if (!start) {
    return (
      <>
        {heading}
        <p>
          You can also open the graph from a sentence in one of your <Link href="/texts">texts</Link> or from a{' '}
          <Link href="/rules">rule</Link>.
        </p>
      </>
    )
  }
  if (!graph) {
    return (
      <>
        {heading}
        <Loading error={error} />
      </>
    )
  }

  // The first node is the start.
  const node = graph.nodes.find((n) => n.id === selected) ?? graph.nodes[0]
  const nothingFound = graph.nodes[0]?.type === 'WORD' && graph.nodes.length === 1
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
              <button className={`node of-${type.toLowerCase()}`} aria-pressed={n === node} onClick={() => select(n.id)}>
                <SentenceText text={n.label} highlights={n.highlights} />
              </button>
            </li>
          ))}
        </ul>
      </section>
    )
  }

  return (
    <>
      {heading}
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
      {nothingFound && !error && <p>None of your sentences has “{graph.nodes[0]?.label}”.</p>}
      <div className="with-panel">
        <GraphCanvas graph={graph} selected={node?.id} onSelect={select} />
        <aside className="panel" aria-label="Details">
          {node && (
            <section aria-label="Selected">
              <h2>{TITLES[node.type]}</h2>
              <p>
                <SentenceText text={node.label} highlights={node.highlights} />
              </p>
              {node.type === 'RULE' && <Link href={`/rules/${node.ruleId}`}>Open the rule page</Link>}
              {node.type === 'SENTENCE' && (
                <Link href={`/texts/${node.textId}?sentence=${node.sentenceId}`}>Open the full text</Link>
              )}
            </section>
          )}
          {words && list('Word or phrase', 'WORD')}
          {list('Rules', 'RULE')}
          {list('Sentences', 'SENTENCE')}
        </aside>
      </div>
    </>
  )
}

/** Starts a graph from a word or phrase. */
function WordForm({ words, onSubmit }: { words: string; onSubmit: () => void }) {
  const [text, setText] = useState(words)

  function show(event: FormEvent) {
    event.preventDefault()
    if (!text.trim()) return
    onSubmit()
    navigate(graphOf(text))
  }

  return (
    <form className="word-form" onSubmit={show}>
      <label>
        Word, phrasal verb or collocation
        <input
          lang="en"
          maxLength={100}
          placeholder="give up"
          value={text}
          onChange={(e) => setText(e.target.value)}
        />
      </label>
      <button className="primary">Show sentences</button>
    </form>
  )
}
