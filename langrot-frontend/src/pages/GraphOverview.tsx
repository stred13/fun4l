import { useState } from 'react'
import { useLoad, type Graph, type RuleSummary } from '../api'
import { GraphCanvas } from '../GraphCanvas'
import { inLanguage, useLanguage, useLanguageOf } from '../language'
import { Link, navigate, useLocation } from '../router'
import { groupRules, type RuleCategory } from '../rule-groups'
import { ErrorMessage, Loading } from '../ui'
import { FullContext } from './FullContext'
import { NodeList } from './NodeList'

const COUNTS = [10, 25, 50, 100, 200, 500]
const DEFAULT_COUNT = 50

/** All sentences, or the ones that use the selected rules. The address holds the number and the rules. */
export function GraphOverview() {
  const language = useLanguage()
  const { params } = useLocation()
  const chosenRules = params.getAll('with')
  const wanted = Number(params.get('count'))
  const count = COUNTS.includes(wanted) ? wanted : DEFAULT_COUNT
  const [selected, setSelected] = useState<string>()
  const rules = useLoad<RuleSummary[]>(inLanguage('/rules', language))

  const query = new URLSearchParams({ limit: String(count) })
  chosenRules.forEach((id) => query.append('rule', id))
  const { data, error } = useLoad<Graph>(inLanguage(`/graph/sentences?${query}`, language))
  useLanguageOf(data)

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
          {groupRules(rules.data ?? []).map((category) => (
            <CategoryChoices
              key={category.name}
              category={category}
              chosen={chosenRules}
              onChange={(next) => show(count, next)}
            />
          ))}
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

type ChoicesProps = { category: RuleCategory; chosen: string[]; onChange: (ruleIds: string[]) => void }

/** The rules of a category. It starts open if the address already has one of them. */
function CategoryChoices({ category, chosen, onChange }: ChoicesProps) {
  const ids = category.groups.flatMap((group) => group.rules.map((rule) => rule.id))
  const selected = ids.filter((id) => chosen.includes(id)).length
  const [open, setOpen] = useState(selected > 0)
  return (
    <details open={open} onToggle={(e) => setOpen(e.currentTarget.open)}>
      <summary>
        {category.name}
        {selected > 0 && ` (${selected} selected)`}
      </summary>
      {category.groups.map((group) => (
        <div key={group.name} role="group" aria-label={group.name ?? category.name}>
          {group.name && <h3>{group.name}</h3>}
          <div className="rule-choices">
            {group.rules.map((rule) => (
              <label key={rule.id}>
                <input
                  type="checkbox"
                  checked={chosen.includes(rule.id)}
                  onChange={(e) => onChange(e.target.checked ? [...chosen, rule.id] : chosen.filter((id) => id !== rule.id))}
                />
                {rule.name} ({rule.exampleCount})
              </label>
            ))}
          </div>
        </div>
      ))}
    </details>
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
              You have no sentences yet. <Link href="/">Add a card to a collection</Link> first.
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
                  <p lang={node.type === 'RULE' ? undefined : graph.language}>{node.label}</p>
                </>
              )}
              {node?.type === 'RULE' && <Link href={`/rules/${node.ruleId}`}>Open the rule page</Link>}
              {node?.type === 'SENTENCE' && (
                <>
                  {rulesOfNode.length > 0 && <p>Uses: {rulesOfNode.join(', ')}</p>}
                  <FullContext textId={node.textId!} sentenceId={node.sentenceId!} />
                  <p>
                    <Link href={`/texts/${node.textId}?sentence=${node.sentenceId}`}>Open the card</Link>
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
