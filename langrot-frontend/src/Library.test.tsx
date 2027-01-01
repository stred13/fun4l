import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import type { Library, LibraryItem } from './api'
import { fakeBackend, mine, open, page, Problem } from './test-backend'

// US-14

const tatoeba = {
  id: 'tatoeba', name: 'Tatoeba', type: 'SENTENCE', licence: 'CC BY 2.0 FR', licenceUrl: 'https://l/1',
  homepage: 'https://tatoeba.org', state: 'READY', items: 20000,
} as const
const dialog = {
  id: 'dailydialog', name: 'DailyDialog', type: 'CONVERSATION', licence: 'CC BY-NC-SA 4.0', licenceUrl: 'https://l/2',
  homepage: 'https://d', state: 'EMPTY', items: 0,
} as const
const library = (more: Partial<Library> = {}): Library => ({
  sources: [tatoeba, dialog],
  topics: [{ id: 'travel', name: 'Travel' }, { id: 'health', name: 'Health' }],
  waiting: 0,
  analyzing: false,
  ...more,
})
const train: LibraryItem = {
  id: 1, type: 'SENTENCE', topic: 'travel', content: 'The train was missed.', source: 'Tatoeba',
  sourceUrl: 'https://tatoeba.org/en/sentences/show/5', rules: [{ id: 'passive', name: 'Passive' }], textId: null, highlights: [],
}
const talk: LibraryItem = {
  ...train, id: 2, type: 'CONVERSATION', topic: 'health', content: 'Are you ill?\n\nYes, I am.', source: 'DailyDialog', rules: [],
}
const rules = [
  { id: 'passive', name: 'Passive', structure: '', level: 'B1', basic: false, category: 'Voice', subcategory: null, exampleCount: 0 },
]

test('gets the content of a source and follows the progress', async () => {
  const states = [
    library({ sources: [{ ...tatoeba, state: 'READY', items: 1 }, dialog], waiting: 1, analyzing: true }),
    library({ sources: [{ ...tatoeba, state: 'READY', items: 1 }, dialog] }),
  ]
  let asked = 0
  fakeBackend({
    'GET /library': () => (asked++ === 0 ? library({ sources: [{ ...tatoeba, state: 'EMPTY', items: 0 }, dialog] }) : states.shift()),
    'POST /library/sources/tatoeba': library({ sources: [{ ...tatoeba, state: 'DOWNLOADING', items: 0 }, dialog] }),
    'GET /library/items': page([train]),
    'GET /rules': rules,
  })
  open('/library')
  const button = await screen.findByRole('button', { name: 'Get content from Tatoeba' })
  expect(screen.getByRole('link', { name: 'CC BY 2.0 FR' }).getAttribute('href')).toBe('https://l/1')
  expect(screen.queryByLabelText('Topic')).toBeNull()
  await userEvent.click(button)
  await screen.findByText(/Downloading/)
  await screen.findByText(/1 item left/)
  await screen.findByText('The train was missed.')
  await vi.waitFor(() => expect(screen.queryByText(/1 item left/)).toBeNull(), { timeout: 5000 })
})

test('says when a download failed, and can try again', async () => {
  fakeBackend({ 'GET /library': library({ sources: [{ ...tatoeba, state: 'FAILED', items: 0 }, dialog] }) })
  open('/library')
  expect((await screen.findByRole('alert')).textContent).toContain('The download did not work')
  screen.getByRole('button', { name: 'Get content from Tatoeba' })
})

test('filters by type, topic and rule, and keeps the filters in the address', async () => {
  fakeBackend({
    'GET /library': library(),
    'GET /rules': rules,
    'GET /library/items?page=1': page([talk], { page: 1, totalPages: 2 }),
    'GET /library/items?topic=travel': page([train, talk], { totalPages: 2 }),
    'GET /library/items?type=SENTENCE&topic=travel': page([train]),
    'GET /library/items?type=SENTENCE&topic=travel&ruleId=passive': page([]),
  })
  open('/library?page=1')
  const turns = within(await screen.findByText('Are you ill?').then((turn) => turn.closest('ol')!))
  expect(turns.getAllByRole('listitem').map((li) => li.textContent)).toEqual(['AAre you ill?', 'BYes, I am.'])

  await userEvent.selectOptions(screen.getByLabelText('Topic'), 'Travel')
  await screen.findByText('The train was missed.')
  expect(screen.getByRole('link', { name: 'Next →' }).getAttribute('href')).toBe('/library?topic=travel&page=1')
  await userEvent.selectOptions(screen.getByLabelText('Type'), 'Sentences')
  await vi.waitFor(() => expect(screen.queryByText('Are you ill?')).toBeNull())
  await userEvent.selectOptions(screen.getByLabelText('Grammar rule'), 'Passive')
  await screen.findByText('Nothing in the library fits these filters.')
  expect(window.location.search).toBe('?type=SENTENCE&topic=travel&ruleId=passive')
})

test('saves an item to my texts', async () => {
  let works = false
  fakeBackend({
    'GET /library': library(),
    'GET /rules': rules,
    'GET /library/items': page([train, { ...talk, textId: 8 }]),
    'POST /library/items/1/save': () => (works ? { textId: 7 } : new Problem(500, 'Something went wrong.')),
  })
  open('/library')
  const save = await screen.findByRole('button', { name: 'Save to my texts: The train was missed.' })
  expect(screen.getAllByRole('link', { name: 'Open the text' }).map((a) => a.getAttribute('href'))).toEqual(['/texts/8'])
  await userEvent.click(save)
  await screen.findByText('Something went wrong.')
  works = true
  await userEvent.click(save)
  await vi.waitFor(() =>
    expect(screen.getAllByRole('link', { name: 'Open the text' }).map((a) => a.getAttribute('href'))).toEqual(['/texts/7', '/texts/8']),
  )
})

test('continues an analysis that stopped', async () => {
  fakeBackend({
    'GET /library': library({ waiting: 3 }),
    'GET /rules': rules,
    'GET /library/items': page([train]),
    'POST /library/analyze': library(),
  })
  open('/library')
  await userEvent.click(await screen.findByRole('button', { name: 'Continue the analysis' }))
  await vi.waitFor(() => expect(screen.queryByText(/not analyzed yet/)).toBeNull())
})

// US-15
test('searches a phrase together with the other filters and highlights it in its turn', async () => {
  const content = 'Smoking?\n\nI gave it up.'
  const found = { ...talk, content, highlights: [{ start: 12, end: 16 }, { start: 20, end: 22 }] }
  fakeBackend({
    'GET /library': library(),
    'GET /rules': rules,
    'GET /library/items?topic=health': page([talk]),
    'GET /library/items?phrase=give+up&topic=health': page([found]),
  })
  open('/library?topic=health')
  await userEvent.type(await screen.findByLabelText('Word or phrase'), 'give up{Enter}')
  await screen.findByText('Smoking?')
  expect([...document.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['gave', 'up'])
  expect(window.location.search).toBe('?topic=health&phrase=give+up')
})

// US-16
test('saves an item to the collection that I choose', async () => {
  const calls = fakeBackend({
    'GET /collections': [mine, { ...mine, id: 2, name: 'Travel', isDefault: false }],
    'GET /library': library(),
    'GET /rules': rules,
    'GET /library/items': page([train]),
    'POST /library/items/1/save?collectionId=2': { textId: 7 },
  })
  open('/library')
  await userEvent.selectOptions(await screen.findByLabelText('Save texts to'), 'Travel')
  await userEvent.click(screen.getByRole('button', { name: /^Save to my texts/ }))
  await screen.findByRole('link', { name: 'Open the text' })
  expect(calls.filter((call) => call.method === 'POST')).toHaveLength(1)
})
