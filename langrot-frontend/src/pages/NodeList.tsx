import type { Graph, GraphNode } from '../api'
import { SentenceText } from '../SentenceText'

type Props = {
  title: string
  type: GraphNode['type']
  graph: Graph
  selected?: GraphNode
  onSelect: (nodeId: string) => void
}

/** The nodes of one type as buttons, for everyone who cannot use the picture. */
export function NodeList({ title, type, graph, selected, onSelect }: Props) {
  const nodes = graph.nodes.filter((node) => node.type === type)
  return (
    <section aria-label={title}>
      <h3>
        {title} ({nodes.length})
      </h3>
      <ul className="node-list">
        {nodes.map((node) => (
          <li key={node.id}>
            <button
              className={`node of-${type.toLowerCase()}`}
              aria-pressed={node.id === selected?.id}
              onClick={() => onSelect(node.id)}
            >
              <SentenceText text={node.label} highlights={node.highlights} />
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
