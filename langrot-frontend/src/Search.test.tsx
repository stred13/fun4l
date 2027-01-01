import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, open, page, text } from './test-backend'

// US-7

const results = (sentence: string, more = {}) => ({
  sentences: page([{ id: 3, textId: 8, text: sentence, note: 'câu điều kiện' }]),
  similarOnly: false,
  rules: [{ id: 'passive', name: 'Passive', structure: 'be + past participle' }],
  vocabulary: [{ id: 1, lemma: 'market', pos: 'NOUN', meaningEn: null, meaningVi: 'chợ', status: 'KNOWN' }],
  ...more,
})
const rules = [{ id: 'passive', name: 'Passive', structure: '', level: 'B1', basic: false, category: 'Passive', subcategory: null, exampleCount: 1 }]
const box = () => screen.getByRole('searchbox') as HTMLInputElement
const pause = (ms: number) => act(() => new Promise((resolve) => setTimeout(resolve, ms)))

test('searches once after a pause and groups the results', async () => {
  const calls = fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'GET /rules': rules,
    'GET /search?q=mark': results('The market opens.'),
  })
  open('/')
  await userEvent.type(box(), 'mark')
  expect(calls.some((call) => call.path.startsWith('/search'))).toBe(false)

  const sentences = within(await screen.findByRole('region', { name: 'Sentences (1)' }))
  expect(sentences.getByRole('link', { name: 'The market opens.' }).getAttribute('href')).toBe('/texts/8?sentence=3')
  sentences.getByText('câu điều kiện')
  within(screen.getByRole('region', { name: 'Rules (1)' })).getByRole('link', { name: 'Passive' })
  within(screen.getByRole('region', { name: 'Vocabulary (1)' })).getByText('chợ')
  expect(calls.filter((call) => call.path.startsWith('/search'))).toHaveLength(1)
  expect(document.activeElement).toBe(box())
})

test('does not search for one character', async () => {
  const calls = fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]) })
  open('/')
  await userEvent.type(box(), 'm ')
  await pause(300)
  expect(calls.some((call) => call.path.startsWith('/search'))).toBe(false)
  expect(window.location.pathname).toBe('/')
})

test('says when only similar words were found', async () => {
  fakeBackend({ 'GET /rules': rules, 'GET /search?q=markt': results('The market opens.', { similarOnly: true }) })
  open('/search?q=markt')
  await screen.findByText(/Nothing matches exactly/)
  expect(box().value).toBe('markt')
})

test('filters sentences by rule and keeps the filter while typing', async () => {
  fakeBackend({
    'GET /rules': rules,
    'GET /search?q=mark': results('The market opens.'),
    'GET /search?q=mark&ruleId=passive': results('The market was closed.'),
    'GET /search?q=marke&ruleId=passive': results('A market was built.'),
  })
  open('/search?q=mark')
  await screen.findByRole('option', { name: 'Passive' })
  await userEvent.selectOptions(await screen.findByLabelText('Only sentences with this rule'), 'Passive')
  await screen.findByText('The market was closed.')
  await userEvent.type(box(), 'e')
  await screen.findByText('A market was built.')
})

test('opening a result empties the box, and the back button brings the search back', async () => {
  fakeBackend({
    'GET /rules': rules,
    'GET /search?q=mark': results('The market opens.'),
    'GET /texts/8': text(),
  })
  open('/search?q=mark')
  await userEvent.click(await screen.findByRole('link', { name: 'The market opens.' }))
  await screen.findByText('It rains.')
  expect(box().value).toBe('')
  window.history.back()
  await screen.findByText('The market opens.')
  expect(box().value).toBe('mark')
})

test('opening a link right after typing stays on that page', async () => {
  fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]), 'GET /rules': rules })
  open('/')
  await userEvent.type(box(), 'mark')
  await userEvent.click(screen.getByRole('link', { name: 'Rules' }))
  await pause(300)
  expect(window.location.pathname).toBe('/rules')
})
