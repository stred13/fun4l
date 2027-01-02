import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, open, page, rule, sentence, text } from './test-backend'

// US-6

const body = 'We went home.'
const went = { start: 3, end: 7, form: 'went', lemma: 'go', pos: 'VERB', features: 'Tense=Past|VerbForm=Fin' }
const go = { id: 4, lemma: 'go', pos: 'VERB', meaningEn: null, meaningVi: 'đi', status: 'LEARNING' }
const analyzed = text({ sentences: [sentence(body, { words: [went], rules: [rule('Past simple', body, 'went')] })] })

test('shows a word and saves it with a meaning', async () => {
  let saved = false
  const calls = fakeBackend({
    'GET /texts/1': analyzed,
    'GET /vocabulary?lemma=go&pos=VERB': () => page(saved ? [go] : []),
    'POST /vocabulary': () => {
      saved = true
      return go
    },
  })
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'went' }))
  const word = within(await screen.findByRole('region', { name: 'Word' }))
  word.getByText('go')
  word.getByText('verb')
  expect(word.getByText('went').parentElement?.textContent).toBe('went (past)')

  await userEvent.click(await word.findByRole('button', { name: 'Save word' }))
  expect(word.getByRole('alert').textContent).toBe('Enter an English or a Vietnamese meaning.')
  await userEvent.type(word.getByLabelText('Vietnamese meaning'), 'đi')
  await userEvent.click(word.getByRole('button', { name: 'Save word' }))
  const link = await word.findByRole('link', { name: 'Open the word page' })
  expect(link.getAttribute('href')).toBe('/vocabulary/4')
  word.getByText('Learning')
  expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
    language: 'en',
    lemma: 'go',
    pos: 'VERB',
    meaningEn: '',
    meaningVi: 'đi',
  })
})

test('a word can be selected while a rule is highlighted', async () => {
  fakeBackend({ 'GET /texts/1': analyzed, 'GET /vocabulary?lemma=go&pos=VERB': page([go]) })
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: /^Past simple/ }))
  await userEvent.click(screen.getByRole('button', { name: 'went' }))
  await screen.findByText(/Saved: đi/)
  expect(document.querySelector('mark')?.textContent).toBe('went')
})

test('filters the list by status', async () => {
  fakeBackend({
    'GET /vocabulary?page=0': page([go, { ...go, id: 5, lemma: 'market', status: 'KNOWN' }]),
    'GET /vocabulary?status=KNOWN&page=0': page([{ ...go, id: 5, lemma: 'market', status: 'KNOWN' }]),
  })
  open('/vocabulary')
  await screen.findByRole('link', { name: 'go' })
  await userEvent.selectOptions(screen.getByLabelText('Show'), 'Known')
  await screen.findByRole('link', { name: 'market' })
  expect(screen.queryByRole('link', { name: 'go' })).toBeNull()
})

test('the word page lists sentences with every form and changes the status', async () => {
  const example = { sentenceId: 1, textId: 9, text: body, note: null, spans: [{ start: 3, end: 7 }] }
  const gone = { ...example, sentenceId: 2, text: 'She has gone.', spans: [{ start: 8, end: 12 }] }
  const calls = fakeBackend({
    'GET /vocabulary/4': go,
    'GET /vocabulary/4/sentences?page=0': page([example, gone]),
    'PATCH /vocabulary/4': { ...go, status: 'KNOWN' },
  })
  open('/vocabulary/4')
  await screen.findByText('My sentences with this word (2)')
  expect([...document.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['went', 'gone'])
  await userEvent.click(screen.getByRole('button', { name: 'Mark as known' }))
  await screen.findByRole('button', { name: 'Mark as learning' })
  expect(calls.at(-1)?.body).toEqual({ status: 'KNOWN' })
})

test('edits and deletes a word', async () => {
  const calls = fakeBackend({
    'GET /vocabulary/4': go,
    'GET /vocabulary/4/sentences?page=0': page([]),
    'PATCH /vocabulary/4': { ...go, meaningEn: 'move' },
    'DELETE /vocabulary/4': undefined,
    'GET /vocabulary?page=0': page([]),
  })
  open('/vocabulary/4')
  await userEvent.click(await screen.findByRole('button', { name: 'Edit meanings' }))
  await userEvent.type(screen.getByLabelText('English meaning'), 'move')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByText('move')
  expect(calls.at(-1)?.body).toEqual({ meaningEn: 'move', meaningVi: 'đi' })

  vi.spyOn(window, 'confirm').mockReturnValue(true)
  await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
  await screen.findByText(/No saved words yet/)
})
