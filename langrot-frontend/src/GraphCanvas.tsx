import cytoscape, { type Core, type NodeSingular, type StylesheetJson } from 'cytoscape'
import { useEffect, useRef } from 'react'
import type { Graph } from './api'

type Props = { graph: Graph; selected?: string; onSelect: (nodeId: string) => void }

const BASE_SIZE = 13

const DARK = '(prefers-color-scheme: dark)'

/** Reads a color of the style sheet, because Cytoscape draws on a canvas and cannot use CSS variables. */
function colorOf(container: HTMLElement, variable: string) {
  const probe = container.appendChild(document.createElement('span'))
  probe.style.color = `var(${variable})`
  const color = getComputedStyle(probe).color
  probe.remove()
  return color
}

function styleFor(container: HTMLElement): StylesheetJson {
  const color = (variable: string) => colorOf(container, variable)
  return [
    {
      selector: 'node',
      style: {
        label: 'data(label)',
        color: color('--ink'),
        'font-family': 'system-ui, Segoe UI, sans-serif',
        'font-size': BASE_SIZE,
        'text-wrap': 'wrap',
        'text-max-width': '150px',
      },
    },
    {
      // Rules are boxes with their name inside. Sentences are circles with the text below. A word is a hexagon.
      selector: 'node[type = "RULE"]',
      style: {
        shape: 'round-rectangle',
        width: 'label',
        height: 'label',
        padding: '10px',
        'background-color': color('--accent'),
        color: color('--on-accent'),
        'font-size': (node: NodeSingular) => node.data('size') ?? BASE_SIZE,
        'z-index': 10,
        'font-weight': 'bold',
        'text-valign': 'center',
      },
    },
    {
      selector: 'node[type = "SENTENCE"]',
      style: {
        width: 22,
        height: 22,
        'background-color': color('--mark'),
        'border-width': 2,
        'border-color': color('--mark-line'),
        'text-valign': 'bottom',
        'text-margin-y': 5,
        'text-background-color': color('--surface'),
        'text-background-opacity': 0.9,
        'text-background-padding': '2px',
      },
    },
    {
      selector: 'node[type = "WORD"]',
      style: {
        shape: 'hexagon',
        width: 'label',
        height: 'label',
        padding: '20px',
        'background-color': color('--ink'),
        color: color('--surface'),
        'font-size': 16,
        'font-weight': 'bold',
        'text-valign': 'center',
      },
    },
    { selector: 'edge', style: { width: 1.5, 'line-color': color('--quiet'), opacity: 0.6 } },
    { selector: 'node.selected', style: { 'border-width': 5, 'border-color': color('--ink') } },
    { selector: 'node[type = "WORD"].selected', style: { 'border-color': color('--mark-line') } },
  ]
}

const shorten = (label: string) => (label.length > 60 ? label.slice(0, 57).trimEnd() + '…' : label)

export function GraphCanvas({ graph, selected, onSelect }: Props) {
  const container = useRef<HTMLDivElement>(null)
  const cy = useRef<Core>(undefined)
  const select = useRef(onSelect)

  useEffect(() => {
    select.current = onSelect
  }, [onSelect])

  useEffect(() => {
    const element = container.current!
    const core = cytoscape({ container: element, style: styleFor(element), minZoom: 0.05, maxZoom: 2.5 })
    core.on('tap', 'node', (event) => select.current(event.target.id()))
    cy.current = core
    const scheme = window.matchMedia(DARK)
    const repaint = () => core.style(styleFor(element))
    scheme.addEventListener('change', repaint)
    return () => {
      scheme.removeEventListener('change', repaint)
      core.destroy()
    }
  }, [])

  useEffect(() => {
    const core = cy.current!
    const nodes = graph.nodes.map((node) => ({ data: { id: node.id, type: node.type, label: shorten(node.label) } }))
    const links = graph.links.map((link) => ({
      data: { id: `${link.sentence}>${link.target}`, source: link.sentence, target: link.target },
    }))
    const wanted = new Set([...nodes, ...links].map((element) => element.data.id))
    // Without links the nodes were in a grid, which is a bad start for the other layout.
    const first = core.edges().empty()
    core.batch(() => {
      core.elements().filter((element) => !wanted.has(element.id())).remove()
      const isNew = (element: { data: { id: string } }) => core.getElementById(element.data.id).empty()
      const newLinks = links.filter(isNew)
      core.add(nodes.filter(isNew).map((node) => ({ ...node, position: besideNeighbor(core, node.data.id, newLinks) })))
      core.add(newLinks)
      // A large graph is drawn smaller, so the names of the rules must grow with it.
      const size = BASE_SIZE * Math.min(4, Math.max(1, Math.sqrt(nodes.length / 25)))
      core.nodes('[type = "RULE"]').data('size', size)
    })
    if (links.length === 0) {
      core.layout({ name: 'grid', animate: false, padding: 40, nodeDimensionsIncludeLabels: true }).run()
      return
    }
    core
      .layout({
        name: 'cose',
        // Nodes that were already there stay near their place.
        randomize: first,
        animate: false,
        padding: 40,
        nodeDimensionsIncludeLabels: true,
        idealEdgeLength: () => 150,
        nodeRepulsion: () => 120_000,
      })
      .run()
  }, [graph])

  useEffect(() => {
    const core = cy.current!
    core.nodes().removeClass('selected')
    if (selected) core.getElementById(selected).addClass('selected')
  }, [selected, graph])

  // The lists next to the picture have the same content for the keyboard and for screen readers.
  return <div ref={container} className="graph" aria-hidden="true" />
}

function besideNeighbor(core: Core, id: string, links: { data: { source: string; target: string } }[]) {
  const link = links.find(({ data }) => {
    const other = data.source === id ? data.target : data.target === id ? data.source : undefined
    return other !== undefined && core.getElementById(other).nonempty()
  })
  const neighbor = link && core.getElementById(link.data.source === id ? link.data.target : link.data.source)
  const { x, y } = neighbor?.position() ?? { x: 0, y: 0 }
  const angle = Math.random() * 2 * Math.PI
  return { x: x + 90 * Math.cos(angle), y: y + 90 * Math.sin(angle) }
}
