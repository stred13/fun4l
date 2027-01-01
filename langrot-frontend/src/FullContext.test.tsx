import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, open, sentence, text } from './test-backend'

// US-5 and US-11: the full context of a selected sentence

vi.mock('./GraphCanvas', () => ({ GraphCanvas: () => null }))

const node = (id: number, textId: number, label: string) => ({
  id: `sentence-${id}`, type: 'SENTENCE', label, sentenceId: id, textId, ruleId: null, highlights: [],
})
const content = 'It rains. We wait.\n\nIt rains. We go home.'
const nodes = [node(3, 7, 'It rains.'), node(4, 7, 'We go home.'), node(5, 8, 'She sings.')]
const answers = {
  'GET /rules': [],
  'GET /graph/sentences?limit=50': { nodes, links: [], hidden: 0 },
  'GET /graph?sentenceId=4': { nodes: [nodes[1]], links: [], hidden: 0 },
  'GET /texts/7': text({
    id: 7,
    content,
    sentences: ['It rains.', 'We wait.', 'It rains.', 'We go home.'].map((body, i) => sentence(body, { id: i + 1 })),
  }),
  'GET /texts/8': text({ id: 8, content: 'She sings.', sentences: [sentence('She sings.', { id: 5 })] }),
}
const showButton = () => screen.findByRole('button', { name: 'Show full context' })
const context = () => screen.getByRole('region', { name: 'Full context' })

test('shows the whole text with the selected sentence marked at its own place', async () => {
  fakeBackend(answers)
  open('/graph')
  await userEvent.click(await screen.findByRole('button', { name: 'It rains.' }))
  await userEvent.click(await showButton())
  expect(context().textContent).toBe(content)
  const mark = context().querySelector('mark')!
  expect(mark.textContent).toBe('It rains.')
  // The second "It rains." is selected, not the first.
  expect(mark.previousSibling?.textContent).toBe('It rains. We wait.\n\n')

  // It stays open for the next sentence of the text.
  await userEvent.click(screen.getByRole('button', { name: 'We go home.' }))
  expect(context().querySelector('mark')!.textContent).toBe('We go home.')
  await userEvent.click(screen.getByRole('button', { name: 'Hide full context' }))
  expect(screen.queryByRole('region', { name: 'Full context' })).toBeNull()
})

test('has no such option for a sentence that is the whole text', async () => {
  const calls = fakeBackend(answers)
  open('/graph')
  await userEvent.click(await screen.findByRole('button', { name: 'We go home.' }))
  await showButton()
  await userEvent.click(screen.getByRole('button', { name: 'She sings.' }))
  await vi.waitFor(() => expect(calls.some((call) => call.path === '/texts/8')).toBe(true))
  within(screen.getByRole('region', { name: 'Selected' })).getByText('She sings.')
  expect(screen.queryByRole('button', { name: /full context/ })).toBeNull()
  expect(screen.queryByRole('alert')).toBeNull()
})

test('works in the graph of one sentence too', async () => {
  fakeBackend(answers)
  open('/graph?sentence=4')
  await userEvent.click(await showButton())
  expect(context().querySelector('mark')!.textContent).toBe('We go home.')
})
