import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import type { Graph } from './api'
import { fakeBackend, open, rule, sentence, text } from './test-backend'

// US-5. jsdom cannot draw, so a list of the nodes and links takes the place of the picture.
vi.mock('./GraphCanvas', () => ({
  GraphCanvas: ({ graph }: { graph: Graph }) => (
    <div data-testid="picture">{graph.links.map((l) => `${l.sentence} ${l.target}`).join(', ')}</div>
  ),
}))

const sentenceNode = (id: number, label: string) =>
  ({ id: `sentence-${id}`, type: 'SENTENCE', label, sentenceId: id, textId: 10 + id, ruleId: null, highlights: [] }) as const
const ruleNode = (id: string, label: string) =>
  ({ id: `rule-${id}`, type: 'RULE', label, sentenceId: null, textId: null, ruleId: id, highlights: [] }) as const
const link = (id: number, ruleId: string) => ({ sentence: `sentence-${id}`, target: `rule-${ruleId}` })

const start = {
  nodes: [sentenceNode(1, 'It was built.'), ruleNode('passive', 'Passive'), ruleNode('past-simple', 'Past simple')],
  links: [link(1, 'passive'), link(1, 'past-simple')],
  hidden: 0,
}
const opened = {
  nodes: [...start.nodes, sentenceNode(2, 'It was sold.')],
  links: [...start.links, link(2, 'passive')],
  hidden: 3,
}
const answers = {
  'GET /texts/11': text(),
  'GET /graph?sentenceId=1': start,
  'GET /graph?sentenceId=1&open=rule-passive': opened,
  'GET /graph?sentenceId=1&hideBasic=true': { ...start, nodes: start.nodes.slice(0, 2), links: [link(1, 'passive')] },
}
const buttons = (region: string) =>
  within(screen.getByRole('region', { name: region }))
    .getAllByRole('button')
    .map((button) => button.textContent)

beforeEach(() => void fakeBackend(answers))

test('opens from a sentence and shows all of its rules', async () => {
  fakeBackend({
    ...answers,
    'GET /texts/11': text({ sentences: [sentence('It was built.', { rules: [rule('Passive', 'It was built.', 'was')] })] }),
  })
  open('/texts/11')
  await userEvent.click(await screen.findByRole('link', { name: 'Show in the graph' }))
  expect((await screen.findByTestId('picture')).textContent).toBe('sentence-1 rule-passive, sentence-1 rule-past-simple')
  expect(buttons('Rules')).toEqual(['Passive', 'Past simple'])
  expect(buttons('Sentences')).toEqual(['It was built.'])
})

test('selecting a rule adds its sentences and says how many are hidden', async () => {
  open('/graph?sentence=1')
  const passive = await screen.findByRole('button', { name: 'Passive' })
  expect(screen.getByRole('status').textContent).toBe('')
  passive.focus()
  await userEvent.keyboard('{Enter}')
  await screen.findByRole('button', { name: 'It was sold.' })
  expect(screen.getByRole('status').textContent).toContain('3 more nodes are hidden')
  expect(screen.getByRole('link', { name: 'Open the rule page' }).getAttribute('href')).toBe('/rules/passive')
})

test('a switch hides basic rules', async () => {
  open('/graph?sentence=1')
  await userEvent.click(await screen.findByLabelText('Hide basic rules'))
  await vi.waitFor(() => expect(buttons('Rules')).toEqual(['Passive']))
})

test('leads back to all sentences', async () => {
  open('/graph?sentence=1')
  expect((await screen.findByRole('link', { name: '← All sentences' })).getAttribute('href')).toBe('/graph')
})
