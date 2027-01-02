import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, mine, open, page, sentence, text } from './test-backend'

// US-17 and US-18

vi.mock('./GraphCanvas', () => ({ GraphCanvas: () => null }))

const deutsch = { id: 7, language: 'de', name: 'Deutsch', isDefault: true, texts: 1 }
const STEHE = 'Ich stehe um sechs Uhr auf.'
const word = (form: string, lemma: string, pos: string, features = '') => ({
  start: STEHE.indexOf(form),
  end: STEHE.indexOf(form) + form.length,
  form,
  lemma,
  pos,
  features,
})
const card = text({
  id: 9,
  language: 'de',
  content: STEHE,
  collection: { id: 7, name: 'Deutsch' },
  sentences: [
    sentence(STEHE, {
      words: [
        word('stehe', 'aufstehen', 'VERB', 'Mood=Ind|Number=Sing|Person=1|Tense=Pres|VerbForm=Fin'),
        word('Uhr', 'Uhr', 'NOUN', 'Case=Acc|Gender=Fem|Number=Plur'),
        word('auf', 'aufstehen', 'VERB'),
      ],
    }),
  ],
})
const german = {
  'GET /collections?language=de': [deutsch],
  'GET /collections/7': deutsch,
  'GET /texts?collectionId=7&page=0': page([card]),
  'GET /texts/pending?language=de': { pending: 0, running: false },
  'GET /texts/9': card,
  'GET /vocabulary?lemma=aufstehen&pos=VERB&language=de': page([]),
  'GET /vocabulary?lemma=Uhr&pos=NOUN&language=de': page([]),
}
const isChosen = (name: string) => screen.getByRole('button', { name }).getAttribute('aria-pressed')
const switchTo = (name: string) => userEvent.click(screen.getByRole('button', { name }))

test('the switch starts with English and shows only the lists of the chosen language', async () => {
  const calls = fakeBackend({
    ...german,
    'POST /collections': { ...deutsch, id: 8, name: 'Lieder' },
    'GET /collections/8': { ...deutsch, id: 8, name: 'Lieder', isDefault: false },
    'GET /texts?collectionId=8&page=0': page([]),
  })
  open('/')
  await screen.findByRole('link', { name: mine.name })
  expect(isChosen('English')).toBe('true')
  expect(isChosen('German')).toBe('false')
  await switchTo('German')
  await screen.findByRole('link', { name: 'Deutsch' })
  expect(screen.queryByRole('link', { name: mine.name })).toBeNull()
  expect(isChosen('German')).toBe('true')
  await userEvent.type(screen.getByRole('textbox', { name: 'New collection' }), 'Lieder')
  await userEvent.click(screen.getByRole('button', { name: 'Create' }))
  await screen.findByRole('heading', { name: 'Lieder' })
  expect(calls.find((call) => call.method === 'POST')!.body).toEqual({ name: 'Lieder', language: 'de' })
})

test('the switch works when the browser stores nothing', async () => {
  fakeBackend(german)
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
    throw new Error('not allowed')
  })
  open('/')
  await switchTo('German')
  await screen.findByRole('link', { name: 'Deutsch' })
})

test('a link to a German card changes the switch, and switching back opens the front page', async () => {
  fakeBackend(german)
  open('/texts/9')
  await waitFor(() => expect(isChosen('German')).toBe('true'))
  expect(screen.getByRole('button', { name: 'stehe' }).closest('span')!.lang).toBe('de')
  await switchTo('English')
  await screen.findByRole('link', { name: mine.name })
  expect(window.location.pathname).toBe('/')
  expect(isChosen('English')).toBe('true')
})

test.each([
  ['/rules/de-passiv', { 'GET /rules/de-passiv': { id: 'de-passiv', language: 'de', name: 'Passiv' } }, 'Passiv'],
  ['/vocabulary/3', { 'GET /vocabulary/3': { id: 3, language: 'de', lemma: 'Uhr', pos: 'NOUN', status: 'KNOWN' } }, 'Uhr'],
  ['/collections/7', german, 'Deutsch'],
])('a link to %s changes the switch', async (path, answers, heading) => {
  fakeBackend({
    ...answers,
    'GET /rules/de-passiv/sentences?page=0': page([]),
    'GET /vocabulary/3/sentences?page=0': page([]),
  })
  open(path)
  await screen.findByRole('heading', { name: heading })
  await waitFor(() => expect(isChosen('German')).toBe('true'))
})

test('both parts of a separable verb show its base form and can be saved', async () => {
  const calls = fakeBackend({ ...german, 'POST /vocabulary': {} })
  open('/texts/9')
  const panel = within(await screen.findByRole('complementary', { name: 'Details' }))
  await userEvent.click(screen.getByRole('button', { name: 'auf' }))
  await panel.findByText('aufstehen')
  await userEvent.click(screen.getByRole('button', { name: 'stehe' }))
  await panel.findByText('aufstehen')
  panel.getByText(/present, singular|singular, first person, present/)
  await userEvent.type(await panel.findByLabelText(/English/), 'get up')
  await userEvent.click(panel.getByRole('button', { name: 'Save word' }))
  await waitFor(() =>
    expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
      lemma: 'aufstehen',
      pos: 'VERB',
      language: 'de',
      meaningEn: 'get up',
      meaningVi: '',
    }),
  )
  await userEvent.click(panel.getByRole('button', { name: 'Make a phrase with this word' }))
  await userEvent.click(screen.getByRole('button', { name: 'auf' }))
  await userEvent.click(screen.getByRole('button', { name: 'Uhr' }))
  expect(panel.getByRole('link', { name: 'Show this phrase in the graph' }).getAttribute('href')).toBe(
    '/graph?words=aufstehen+Uhr',
  )
})

test('a German noun shows its gender and case', async () => {
  fakeBackend(german)
  open('/texts/9')
  await userEvent.click(await screen.findByRole('button', { name: 'Uhr' }))
  await screen.findByText(/accusative, feminine, plural/)
})

test('the preview uses the language of the collection', async () => {
  const calls = fakeBackend({ ...german, 'POST /texts/preview': { sentences: [sentence('Es regnet.')] } })
  open('/collections/7')
  await userEvent.type(await screen.findByRole('textbox', { name: 'Text' }), 'Es regnet.')
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))
  await screen.findByRole('heading', { name: 'Analysis' })
  expect(calls.find((call) => call.method === 'POST')!.body).toEqual({ content: 'Es regnet.', language: 'de' })
})

test('the search keeps the words but not the rule of the other language', async () => {
  const results = { sentences: page([]), similarOnly: false, rules: [], vocabulary: [] }
  const calls = fakeBackend({
    'GET /rules': [],
    'GET /rules?language=de': [],
    'GET /search?q=war&ruleId=passive': results,
    'GET /search?q=war&language=de': results,
  })
  open('/search?q=war&ruleId=passive')
  await screen.findByText('No sentences found.')
  await switchTo('German')
  await waitFor(() => expect(calls.map((call) => call.path)).toContain('/search?q=war&language=de'))
  expect(window.location.search).toBe('?q=war')
})

test.each(['/graph?rule=de-passiv', '/graph?with=de-passiv'])('a link to %s changes the switch', async (path) => {
  const graph = {
    language: 'de',
    nodes: [{ id: 'rule-de-passiv', type: 'RULE', label: 'Passiv', ruleId: 'de-passiv', highlights: [] }],
    links: [],
    hidden: 0,
  }
  fakeBackend({
    'GET /rules': [],
    'GET /rules?language=de': [],
    'GET /graph?ruleId=de-passiv': graph,
    'GET /graph/sentences?limit=50&rule=de-passiv': graph,
    'GET /graph/sentences?limit=50&rule=de-passiv&language=de': graph,
  })
  open(path)
  await waitFor(() => expect(isChosen('German')).toBe('true'))
})

// The last test, because pages that load later would get the new modules.
test('the browser remembers the language', async () => {
  fakeBackend(german)
  open('/')
  await switchTo('German')
  expect(localStorage.getItem('language')).toBe('de')
  // As after a reload.
  vi.resetModules()
  const { useLanguage } = await import('./language')
  const { renderHook } = await import('@testing-library/react')
  expect(renderHook(() => useLanguage()).result.current).toBe('de')
})
