import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import type { Graph } from './api'
import { fakeBackend, open, page, rule, sentence, text } from './test-backend'

// US-10

vi.mock('./GraphCanvas', () => ({
  GraphCanvas: ({ graph }: { graph: Graph }) => <div data-testid="picture">{graph.links.length} links</div>,
}))

const body = 'She gave it up.'
const word = (form: string, lemma: string) => {
  const start = body.indexOf(form)
  return { start, end: start + form.length, form, lemma, pos: 'X', features: '' }
}
const words = [word('She', 'she'), word('gave', 'give'), word('it', 'it'), word('up', 'up')]
const phraseNode = { id: 'word-give up', type: 'WORD', label: 'give up', sentenceId: null, textId: null, ruleId: null, highlights: [] }
const sentenceNode = {
  id: 'sentence-1',
  type: 'SENTENCE',
  label: body,
  sentenceId: 1,
  textId: 9,
  ruleId: null,
  highlights: [
    { start: 4, end: 8 },
    { start: 12, end: 14 },
  ],
}
const found = { nodes: [phraseNode, sentenceNode], links: [{ sentence: 'sentence-1', target: 'word-give up' }], hidden: 0 }
const answers = {
  'GET /rules': [],
  'GET /graph/sentences?limit=50': { nodes: [], links: [], hidden: 0 },
  'GET /graph?words=give+up': found,
  'GET /graph?words=gave+up': found,
  'GET /texts/9': text({ sentences: [sentence(body, { words, rules: [rule('Phrasal verb', body, 'gave', 'up')] })] }),
  'GET /vocabulary?lemma=give&pos=X': page([]),
}

test('typing a phrase shows its sentences with the words highlighted', async () => {
  fakeBackend(answers)
  open('/graph')
  await userEvent.type(await screen.findByLabelText('Word, phrasal verb or collocation'), 'gave up{Enter}')
  expect((await screen.findByTestId('picture')).textContent).toBe('1 links')
  within(screen.getByRole('region', { name: 'Selected' })).getByText('give up')
  const sentences = screen.getByRole('region', { name: 'Sentences' })
  expect([...sentences.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['gave', 'up'])
})

test('says when no sentence has the word', async () => {
  fakeBackend({ 'GET /graph?words=zebra': { nodes: [{ ...phraseNode, label: 'zebra' }], links: [], hidden: 0 } })
  open('/graph?words=zebra')
  await screen.findByText('None of your sentences has “zebra”.')
})

test('several words of a sentence make a phrase', async () => {
  fakeBackend(answers)
  open('/texts/9')
  await userEvent.click(await screen.findByRole('button', { name: 'gave' }))
  expect(screen.getByRole('link', { name: 'Show this word in the graph' }).getAttribute('href')).toBe('/graph?words=give')
  await userEvent.click(screen.getByRole('button', { name: 'Make a phrase with this word' }))
  await userEvent.click(screen.getByRole('button', { name: 'up' }))
  await userEvent.click(screen.getByRole('button', { name: 'it' }))
  await userEvent.click(screen.getByRole('button', { name: 'it' }))
  expect(screen.getByRole('status').textContent).toBe('give up')
  await userEvent.click(screen.getByRole('link', { name: 'Show this phrase in the graph' }))
  await screen.findByTestId('picture')
})

test('a phrasal verb that the app found has a link to the graph', async () => {
  fakeBackend(answers)
  open('/texts/9')
  await userEvent.click(await screen.findByRole('button', { name: /^Phrasal verb/ }))
  const link = screen.getByRole('link', { name: 'Show “give up” in the graph' })
  expect(link.getAttribute('href')).toBe('/graph?words=give+up')
})
