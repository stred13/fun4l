import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, open, openCollection, page, Problem, rule, sentence, text } from './test-backend'

// US-1

test('saves a text with its note and source and shows its sentences', async () => {
  const saved = text({ id: 7, note: 'weather', sentences: [sentence('It rains.'), sentence('We stay.', { id: 2 })] })
  const calls = fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]), 'POST /texts': saved, 'GET /texts/7': saved })
  await openCollection()
  await userEvent.type(screen.getByLabelText('Text'), 'It rains. We stay.')
  await userEvent.type(screen.getByLabelText('Note (optional)'), 'weather')
  await userEvent.type(screen.getByLabelText('Source (optional)'), 'a friend')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await screen.findByText('We stay.')
  screen.getByText('It rains.')
  screen.getByText('weather')
  expect(window.location.pathname).toBe('/texts/7')
  expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
    content: 'It rains. We stay.',
    note: 'weather',
    source: 'a friend',
    collectionId: 1,
  })
})

test('rejects a blank or too long text with a clear message', async () => {
  const calls = fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]) })
  await openCollection()
  await userEvent.type(screen.getByLabelText('Text'), '   ')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect((await screen.findByRole('alert')).textContent).toBe('Enter a text first.')

  await userEvent.click(screen.getByLabelText('Text'))
  await userEvent.paste('a'.repeat(10_001))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect((await screen.findByRole('alert')).textContent).toContain('10,000')
  expect(calls.some((call) => call.method === 'POST')).toBe(false)
})

test('a text that is not analyzed yet can be analyzed again', async () => {
  let available = false
  fakeBackend({
    'GET /texts/1': text({ status: 'PENDING', sentences: [] }),
    'POST /texts/1/analyze': () => (available ? text() : new Problem(503, 'The analyzer is not available.')),
  })
  open('/texts/1')
  await screen.findByText('Not analyzed yet')
  screen.getByText('It rains.')
  await userEvent.click(screen.getByRole('button', { name: 'Analyze again' }))
  expect((await screen.findByRole('alert')).textContent).toBe('The analyzer is not available.')

  available = true
  await userEvent.click(screen.getByRole('button', { name: 'Analyze again' }))
  await screen.findByRole('list')
  expect(screen.queryByText('Not analyzed yet')).toBeNull()
  expect(screen.queryByRole('alert')).toBeNull()
})

test('lists texts in pages', async () => {
  fakeBackend({
    'GET /texts?collectionId=1&page=0': page([text({ content: 'New text' })], { totalPages: 2 }),
    'GET /texts?collectionId=1&page=1': page([text({ content: 'Old text' })], { page: 1, totalPages: 2 }),
  })
  await openCollection()
  await screen.findByRole('link', { name: 'New text' })
  await userEvent.click(screen.getByRole('link', { name: 'Next →' }))
  await screen.findByRole('link', { name: 'Old text' })
  expect(screen.getByRole('link', { name: 'Page 2' }).getAttribute('aria-current')).toBe('page')
})

test('says when the backend is not running', async () => {
  fakeBackend({})
  await openCollection()
  expect((await screen.findByRole('alert')).textContent).toContain('cannot be reached')
})

const body = 'We went home.'
const went = { start: 3, end: 7, form: 'went', lemma: 'go', pos: 'VERB', features: '' }
const preview = {
  sentences: [
    { text: body, words: [went], rules: [rule('Past simple', body, 'went')], phrases: [] },
    { text: 'Hi.', words: [], rules: [], phrases: [] },
  ],
}

test('Analyze shows the sentences with their grammar and words, and saves nothing', async () => {
  const calls = fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]), 'POST /texts/preview': preview })
  await openCollection()
  await userEvent.type(screen.getByLabelText('Text'), 'We went home. Hi.')
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))

  const result = within(await screen.findByRole('region', { name: 'Analysis' }))
  result.getByText(/not saved yet/)
  await userEvent.click(result.getByRole('button', { name: /^Past simple/ }))
  expect(document.querySelector('mark')?.textContent).toBe('went')
  await userEvent.click(result.getByRole('button', { name: 'went' }))
  result.getByText('go')
  expect(result.queryByRole('button', { name: /Remove|Add a missing rule/ })).toBeNull()
  expect(result.queryByRole('link')).toBeNull()

  await userEvent.click(result.getByRole('button', { name: 'Show the grammar of: Hi.' }))
  result.getByText('No grammar rule was found in this sentence.')
  expect(window.location.pathname).toBe('/collections/1')
  expect(calls.filter((call) => call.method === 'POST').map((call) => call.path)).toEqual(['/texts/preview'])
})

test('the analysis disappears when the text changes, and Save still works after it', async () => {
  const saved = text({ id: 7 })
  const calls = fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'POST /texts/preview': preview,
    'POST /texts': saved,
    'GET /texts/7': saved,
  })
  await openCollection()
  await userEvent.type(screen.getByLabelText('Text'), body)
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))
  await screen.findByRole('region', { name: 'Analysis' })
  await userEvent.type(screen.getByLabelText('Note (optional)'), 'n')
  screen.getByRole('region', { name: 'Analysis' })
  await userEvent.type(screen.getByLabelText('Text'), '!')
  expect(screen.queryByRole('region', { name: 'Analysis' })).toBeNull()

  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByRole('button', { name: 'Analyze again' })
  expect(calls.find((call) => call.path === '/texts' && call.method === 'POST')?.body).toEqual({
    content: body + '!',
    note: 'n',
    source: '',
    collectionId: 1,
  })
})

test('Analyze explains what is wrong', async () => {
  fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'POST /texts/preview': new Problem(503, 'The analyzer is not available.'),
  })
  await openCollection()
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))
  expect((await screen.findByRole('alert')).textContent).toBe('Enter a text first.')
  await userEvent.type(screen.getByLabelText('Text'), body)
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))
  await screen.findByText('The analyzer is not available.')
})
