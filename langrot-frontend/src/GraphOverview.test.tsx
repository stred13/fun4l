import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import type { Graph } from './api'
import { fakeBackend, open, text } from './test-backend'

// US-11

vi.mock('./GraphCanvas', () => ({
  GraphCanvas: ({ graph }: { graph: Graph }) => (
    <div data-testid="picture">{graph.links.map((l) => `${l.sentence} ${l.target}`).join(', ')}</div>
  ),
}))

const sentenceNode = (id: number, label: string) => ({
  id: `sentence-${id}`, type: 'SENTENCE', label, sentenceId: id, textId: 10 + id, ruleId: null, highlights: [],
})
const ruleNode = (id: string, label: string) => ({
  id: `rule-${id}`, type: 'RULE', label, sentenceId: null, textId: null, ruleId: id, highlights: [],
})
const link = (id: number, ruleId: string) => ({ sentence: `sentence-${id}`, target: `rule-${ruleId}` })
const summary = (id: string, name: string, category: string, subcategory: string | null) => ({
  id, name, structure: '', level: 'B1', basic: false, category, subcategory, exampleCount: 2,
})

const built = sentenceNode(1, 'It was built.')
const sold = sentenceNode(2, 'It was sold.')
const rains = sentenceNode(3, 'It rains.')
const passive = ruleNode('passive', 'Passive')
const gerund = ruleNode('gerund', 'Gerund')
const answers = {
  'GET /texts/11': text(),
  'GET /rules': [summary('passive', 'Passive', 'Voice', null), summary('gerund', 'Gerund', 'Verb patterns', '-ing')],
  'GET /graph/sentences?limit=50': { nodes: [rains, sold, built], links: [], hidden: 4 },
  'GET /graph/sentences?limit=100': { nodes: [rains, sold, built], links: [], hidden: 0 },
  'GET /graph/sentences?limit=100&rule=passive': {
    nodes: [passive, sold, built],
    links: [link(1, 'passive'), link(2, 'passive')],
    hidden: 0,
  },
  'GET /graph/sentences?limit=100&rule=passive&rule=gerund': {
    nodes: [passive, gerund, sold, built],
    links: [link(1, 'gerund'), link(1, 'passive'), link(2, 'passive')],
    hidden: 0,
  },
}
const buttons = (region: string) =>
  within(screen.getByRole('region', { name: region }))
    .getAllByRole('button')
    .map((button) => button.textContent)

test('shows all sentences, and as many as I choose', async () => {
  fakeBackend(answers)
  open('/graph')
  await screen.findByTestId('picture')
  expect(buttons('Sentences')).toEqual(['It rains.', 'It was sold.', 'It was built.'])
  expect(screen.getByRole('status').textContent).toContain('4 more sentences are not shown')
  await userEvent.selectOptions(screen.getByLabelText(/Number of sentences/), '100')
  await vi.waitFor(() => expect(screen.getByRole('status').textContent).toBe(''))
  expect(window.location.search).toBe('?count=100')
})

test('shows the selected rules with their sentences', async () => {
  fakeBackend(answers)
  open('/graph?count=100')
  await userEvent.click(await screen.findByLabelText('Passive (2)'))
  await vi.waitFor(() => expect(buttons('Sentences')).toEqual(['It was sold.', 'It was built.']))
  await userEvent.click(screen.getByLabelText('Gerund (2)'))
  await vi.waitFor(() => expect(buttons('Rules')).toEqual(['Passive', 'Gerund']))
  expect(screen.getByTestId('picture').textContent).toBe(
    'sentence-1 rule-gerund, sentence-1 rule-passive, sentence-2 rule-passive',
  )

  await userEvent.click(screen.getByRole('button', { name: 'It was built.' }))
  const details = within(screen.getByRole('region', { name: 'Selected' }))
  details.getByText('Uses: Gerund, Passive')
  expect(details.getByRole('link', { name: 'Open the full text' }).getAttribute('href')).toBe('/texts/11?sentence=1')
  expect(details.getByRole('link', { name: /only this sentence/ }).getAttribute('href')).toBe('/graph?sentence=1')

  await userEvent.click(screen.getByRole('button', { name: 'Clear the rules' }))
  await screen.findByRole('button', { name: 'It rains.' })
  expect(window.location.search).toBe('?count=100')
})

test('the address opens the same graph again', async () => {
  fakeBackend(answers)
  open('/graph?count=100&with=passive')
  expect(((await screen.findByLabelText('Passive (2)')) as HTMLInputElement).checked).toBe(true)
  expect((screen.getByLabelText(/Number of sentences/) as HTMLSelectElement).value).toBe('100')
  await vi.waitFor(() => expect(buttons('Rules')).toEqual(['Passive']))
})

test('says when there is nothing to show', async () => {
  fakeBackend({
    ...answers,
    'GET /graph/sentences?limit=50': { nodes: [], links: [], hidden: 0 },
    'GET /graph/sentences?limit=50&rule=gerund': { nodes: [gerund], links: [], hidden: 0 },
  })
  open('/graph')
  await screen.findByText(/You have no sentences yet/)
  await userEvent.click(await screen.findByLabelText('Gerund (2)'))
  await screen.findByText('None of your sentences uses the selected rules.')
  expect(buttons('Rules')).toEqual(['Gerund'])
})
