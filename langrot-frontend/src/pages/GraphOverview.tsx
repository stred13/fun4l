import { useState } from 'react'
import { useLoad, type Graph, type RuleSummary } from '../api'
import { GraphCanvas } from '../GraphCanvas'
import { Link, navigate, useLocation } from '../router'
import { ErrorMessage, Loading } from '../ui'
import { NodeList } from './NodeList'

const COUNTS = [10, 25, 50, 100, 200, 500]
const DEFAULT_COUNT = 50

/** All sentences, or the ones that use the selected rules. The address holds the number and the rules. */
export function GraphOverview() {
  const { params } = useLocation()
  const chosenRules = params.getAll('with')
  const wanted = Number(params.get('count'))
  const count = COUNTS.includes(wanted) ? wanted : DEFAULT_COUNT
  const [selected, setSelected] = useState<string>()
  const rules = useLoad<RuleSummary[]>('/rules')

  const query = new URLSearchParams({ limit: String(count) })
  chosenRules.forEach((id) => query.append('rule', id))
  const { data, error } = useLoad<Graph>(`/graph/sentences?${query}`)

  // Keep the picture while the next one loads.
  const [shown, setShown] = useState(data)
  if (data && data !== shown) setShown(data)
  const graph = data ?? shown

  function show(nextCount: number, nextRules: string[]) {
    const next = new URLSearchParams()
    if (nextCount !== DEFAULT_COUNT) next.set('count', String(nextCount))
    nextRules.forEach((id) => next.append('with', id))
    navigate(next.size > 0 ? `/graph?${next}` : '/graph', { replace: true })
  }

  return (
    <>
      <div className="overview">
        <label>
          Number of sentences{' '}
          <select value={count} onChange={(e) => show(Number(e.target.value), chosenRules)}>
            {COUNTS.map((n) => (
              <option key={n}>{n}</option>
            ))}
          </select>
        </label>
        <fieldset>
          <legend>Grammar rules to show</legend>
          <div className="rule-choices">
            {rules.data?.map((rule) => (
              <label key={rule.id}>
                <input
                  type="checkbox"
                  checked={chosenRules.includes(rule.id)}
                  onChange={(e) =>
                    show(count, e.target.checked ? [...chosenRules, rule.id] : chosenRules.filter((id) => id !== rule.id))
                  }
                />
                {rule.name} ({rule.exampleCount})
              </label>
            ))}
          </div>
          <ErrorMessage>{rules.error}</ErrorMessage>
          {chosenRules.length > 0 && (
            <div className="actions">
              <button onClick={() => show(count, [])}>Clear the rules</button>
            </div>
          )}
        </fieldset>
      </div>
      {graph ? (
        <>
          <ErrorMessage>{error}</ErrorMessage>
          <Sentences graph={graph} withRules={chosenRules.length > 0} selected={selected} onSelect={setSelected} />
        </>
      ) : (
        <Loading error={error} />
      )}
    </>
  )
}

type Props = { graph: Graph; withRules: boolean; selected?: string; onSelect: (nodeId: string) => void }

function Sentences({ graph, withRules, selected, onSelect }: Props) {
  const node = graph.nodes.find((n) => n.id === selected)
  const rulesOfNode = graph.links
    .filter((link) => link.sentence === node?.id)
    .map((link) => graph.nodes.find((n) => n.id === link.target)?.label)
  const { hidden } = graph
  const empty = !graph.nodes.some((n) => n.type === 'SENTENCE')

  return (
    <>
      <p role="status" className="warning">
        {hidden > 0 &&
          `${hidden.toLocaleString('en')} more ${hidden === 1 ? 'sentence is' : 'sentences are'} not shown. The newest are shown first.`}
      </p>
      {empty && (
        <p>
          {withRules ? (
            'None of your sentences uses the selected rules.'
          ) : (
            <>
              You have no sentences yet. <Link href="/texts">Add a text</Link> first.
            </>
          )}
        </p>
      )}
      {graph.nodes.length > 0 && (
        <div className="with-panel">
          <GraphCanvas graph={graph} selected={node?.id} onSelect={onSelect} />
          <aside className="panel" aria-label="Details">
            <section aria-label="Selected">
              {!node && <p>Select a sentence or a rule to see more about it.</p>}
              {node && (
                <>
                  <h2>{node.type === 'RULE' ? 'Selected rule' : 'Selected sentence'}</h2>
                  <p lang="en">{node.label}</p>
                </>
              )}
              {node?.type === 'RULE' && <Link href={`/rules/${node.ruleId}`}>Open the rule page</Link>}
              {node?.type === 'SENTENCE' && (
                <>
                  {rulesOfNode.length > 0 && <p>Uses: {rulesOfNode.join(', ')}</p>}
                  <p>
                    <Link href={`/texts/${node.textId}?sentence=${node.sentenceId}`}>Open the full text</Link>
                  </p>
                  <p>
                    <Link href={`/graph?sentence=${node.sentenceId}`}>Show only this sentence with all its rules</Link>
                  </p>
                </>
              )}
            </section>
            {withRules && <NodeList title="Rules" type="RULE" graph={graph} selected={node} onSelect={onSelect} />}
            <NodeList title="Sentences" type="SENTENCE" graph={graph} selected={node} onSelect={onSelect} />
          </aside>
        </div>
      )}
    </>
  )
}
