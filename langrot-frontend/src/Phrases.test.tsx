import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import type { FoundPhrase, LibraryItem, Phrase } from './api'
import { fakeBackend, open, openCollection, page, Problem, rule, sentence, text } from './test-backend'

// US-15

const body = 'She gave it up and made a decision.'
const spans = (...words: string[]) => [words.map((w) => ({ start: body.indexOf(w), end: body.indexOf(w) + w.length }))]
const giveUp: FoundPhrase = {
  id: 1, text: 'give up', kind: 'PHRASAL_VERB', meaningVi: 'từ bỏ', matches: spans('gave', 'up'),
  meanings: [{ definition: 'To stop doing something.', example: 'He gave up smoking.' }],
}
const decide: FoundPhrase = {
  id: 2, text: 'make a decision', kind: 'COLLOCATION', meaningVi: null, matches: spans('made', 'decision'),
  meanings: [{ definition: 'To decide.', example: 'We must make a decision.' }],
}
const phrase = (found: FoundPhrase, source: Phrase['source']): Phrase => ({
  id: found.id, language: 'en', text: found.text, kind: found.kind, meaningVi: found.meaningVi, meanings: found.meanings, source,
})
const analyzed = sentence(body, { phrases: [giveUp, decide], rules: [rule('Past simple', body, 'made')] })
const marked = () => [...document.querySelectorAll('.sentences mark')].map((mark) => mark.textContent)

const emptyLibrary = { sources: [{ id: 'tatoeba', items: 0 }], topics: [], waiting: 0, analyzing: false }
const inLibrary: LibraryItem[] = [1, 2, 3, 4, 5, 6].map((id) => ({
  id, type: 'SENTENCE', topic: 'health', content: `I stop ${id}.`, source: 'Tatoeba', sourceUrl: 'https://t', rules: [], textId: null,
  highlights: id === 1 ? [{ start: 2, end: 6 }] : [],
}))

test('a text shows its phrases with their meanings and highlights them', async () => {
  fakeBackend({ 'GET /texts/1': text({ sentences: [analyzed] }) })
  open('/texts/1')
  const phrases = within(await screen.findByRole('region', { name: 'Phrasal verbs and collocations' }))
  await userEvent.click(phrases.getByRole('button', { name: /give up/ }))
  expect(marked()).toEqual(['gave', 'up'])
  phrases.getByText('He gave up smoking.')
  phrases.getByText('từ bỏ')
  expect(phrases.getByRole('link', { name: /page of this phrase/ }).getAttribute('href')).toBe('/phrases/1')
  // A rule and a phrase are never highlighted together.
  await userEvent.click(screen.getByRole('button', { name: /^Past simple/ }))
  expect(marked()).toEqual(['made'])
  expect(phrases.queryByText('He gave up smoking.')).toBeNull()
})

test('a text that is not saved shows its phrases too', async () => {
  fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'POST /texts/preview': { sentences: [analyzed, sentence('It rains.')] },
  })
  await openCollection()
  await userEvent.type(await screen.findByLabelText('Text'), body)
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))
  await userEvent.click(await screen.findByRole('button', { name: /make a decision/ }))
  expect(marked()).toEqual(['made', 'decision'])
  expect(screen.queryByRole('link', { name: /page of this phrase/ })).toBeNull()
  await userEvent.click(screen.getByRole('button', { name: 'Show the grammar of: It rains.' }))
  screen.getByText('No known phrase was found in this sentence.')
})

test('lists, filters and searches the phrases', async () => {
  fakeBackend({
    'GET /phrases/suggestions': [],
    'GET /phrases': page([phrase(giveUp, 'WIKTIONARY'), phrase(decide, 'MINE')], { totalPages: 2 }),
    'GET /phrases?kind=COLLOCATION': page([phrase(decide, 'MINE')]),
    'GET /phrases?q=give&kind=COLLOCATION': page([]),
  })
  open('/phrases')
  await screen.findByText('To stop doing something.')
  expect(screen.getByRole('link', { name: 'Next →' }).getAttribute('href')).toBe('/phrases?page=1')
  const list = within(screen.getByRole('region', { name: /All phrases/ }))
  await userEvent.selectOptions(list.getByLabelText('Kind'), 'Collocations')
  await vi.waitFor(() => expect(list.queryByText('To stop doing something.')).toBeNull())
  await list.findByText('To decide.')
  await userEvent.type(list.getByLabelText('Find a phrase'), 'give{Enter}')
  await list.findByText('No phrases found.')
})

test('adds a phrase with two meanings', async () => {
  let taken = true
  const calls = fakeBackend({
    'GET /phrases/suggestions': [],
    'GET /phrases': page([]),
    'POST /phrases': () => (taken ? new Problem(409, 'You already have “give up”.') : phrase(giveUp, 'MINE')),
    'GET /phrases/1': phrase(giveUp, 'MINE'),
    'GET /phrases/1/sentences?page=0': page([]),
    'GET /library': emptyLibrary,
    'GET /library/items?phrase=give+up': page([]),
  })
  open('/phrases')
  await userEvent.click(await screen.findByText('Add a phrase'))
  const form = within(screen.getByRole('form', { name: 'Add a phrase' }))
  await userEvent.type(form.getByLabelText('Phrase'), 'give up')
  await userEvent.type(form.getByLabelText('Definition'), 'To stop.')
  await userEvent.click(form.getByRole('button', { name: 'Save' }))
  form.getByText('Every meaning needs a definition and an example sentence.')
  await userEvent.type(form.getByLabelText('Example sentence'), 'I give up.')
  await userEvent.click(form.getByRole('button', { name: 'Add another meaning' }))
  const second = within(form.getByRole('group', { name: 'Meaning 2' }))
  await userEvent.type(second.getByLabelText('Definition'), 'To lose.')
  await userEvent.type(second.getByLabelText('Example sentence'), 'They gave up.')
  await userEvent.click(form.getByRole('button', { name: 'Save' }))
  await form.findByText('You already have “give up”.')
  taken = false
  await userEvent.click(form.getByRole('button', { name: 'Save' }))
  await screen.findByRole('heading', { name: 'give up' })
  screen.getByText('Added by me')
  expect(calls.filter((call) => call.method === 'POST').at(-1)!.body).toEqual({
    language: 'en',
    kind: 'PHRASAL_VERB',
    text: 'give up',
    meanings: [
      { definition: 'To stop.', example: 'I give up.' },
      { definition: 'To lose.', example: 'They gave up.' },
    ],
    meaningVi: '',
  })
})

test('the page of a phrase shows my sentences, and I can edit and delete it', async () => {
  const calls = fakeBackend({
    'GET /phrases/1': { ...phrase(giveUp, 'WIKTIONARY'), meaningVi: null },
    'GET /phrases/1/sentences?page=0': page([{ sentenceId: 5, textId: 6, text: body, note: null, spans: giveUp.matches[0] }]),
    'GET /library': {
      sources: [{ id: 'tatoeba', items: 9 }], topics: [{ id: 'health', name: 'Health' }], waiting: 2, analyzing: false,
    },
    'GET /library/items?phrase=give+up': { ...page(inLibrary), totalItems: 6 },
    'PATCH /phrases/1': phrase(giveUp, 'WIKTIONARY'),
    'DELETE /phrases/1': undefined,
    'GET /phrases/suggestions': [],
    'GET /phrases': page([]),
  })
  open('/phrases/1')
  expect((await screen.findByRole('link', { name: 'Wiktionary' })).getAttribute('href')).toBe('https://en.wiktionary.org/wiki/give_up')
  await screen.findByText('My sentences (1)')
  const library = within(await screen.findByRole('region', { name: 'In the library (6)' }))
  await library.findByText(/2 library items are not analyzed yet/)
  expect(library.getAllByRole('button', { name: /^Save to my cards/ })).toHaveLength(5)
  expect(library.getByRole('link', { name: 'Show all 6 in the library' }).getAttribute('href')).toBe('/library?phrase=give+up')
  expect([...document.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['gave', 'up', 'stop'])
  await userEvent.click(screen.getByRole('button', { name: 'Edit' }))
  await userEvent.type(screen.getByLabelText(/Vietnamese/), 'từ bỏ')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByText('từ bỏ')
  expect(calls.find((call) => call.method === 'PATCH')!.body).toEqual({ meanings: giveUp.meanings, meaningVi: 'từ bỏ' })
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
  await screen.findByRole('heading', { name: 'Phrases' })
})

test('adds or ignores a suggestion', async () => {
  const example = { sentenceId: 5, textId: 6, text: body, spans: decide.matches[0] }
  const calls = fakeBackend({
    'GET /phrases/suggestions': [
      { text: 'make decision', count: 3, examples: [example] },
      { text: 'red car', count: 4, examples: [] },
    ],
    'POST /phrases/suggestions/ignore': undefined,
    'GET /phrases': page([]),
  })
  open('/phrases')
  await userEvent.click(await screen.findByText('Suggestions from my cards (2)'))
  await userEvent.click(screen.getByRole('button', { name: 'Ignore red car' }))
  await screen.findByText('Suggestions from my cards (1)')
  expect(calls.find((call) => call.method === 'POST')!.body).toEqual({ text: 'red car', language: 'en' })
  await userEvent.click(screen.getByRole('button', { name: 'Add make decision' }))
  const form = within(screen.getAllByRole('form', { name: 'Add a phrase' }).at(-1)!)
  expect((form.getByLabelText('Phrase') as HTMLInputElement).value).toBe('make decision')
  expect((form.getByLabelText('Kind') as HTMLSelectElement).value).toBe('COLLOCATION')
  expect((form.getByLabelText('Example sentence') as HTMLInputElement).value).toBe(body)
})
