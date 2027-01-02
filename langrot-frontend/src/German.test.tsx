import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import { chooseLanguage } from './language'
import { fakeBackend, open, page } from './test-backend'

// US-19 and US-20 in German

const freuen = {
  id: 5,
  language: 'de',
  text: 'sich freuen auf',
  kind: 'VERB_PREPOSITION',
  source: 'APP',
  meaningVi: null,
  meanings: [
    { definition: 'To look forward to something (auf + accusative).', example: 'Ich freue mich auf das Wochenende.' },
  ],
}

beforeEach(() => chooseLanguage('de'))

test('the phrases page has the German kinds, and I can add a separable verb', async () => {
  const mine = { ...freuen, id: 6, text: 'herumfeilen', kind: 'SEPARABLE_VERB', source: 'MINE' }
  const calls = fakeBackend({
    'GET /phrases/suggestions?language=de': [],
    'GET /phrases?language=de': page([freuen]),
    'GET /phrases?kind=VERB_PREPOSITION&language=de': page([freuen]),
    'POST /phrases': mine,
    'GET /phrases/6': mine,
    'GET /phrases/6/sentences?page=0': page([]),
  })
  open('/phrases')
  await screen.findByRole('link', { name: 'sich freuen auf' })
  const kinds = screen.getAllByRole('combobox', { name: 'Kind' }).at(-1)!
  expect(within(kinds).getAllByRole('option').map((option) => option.textContent)).toEqual([
    'Separable verbs, verbs with a preposition and collocations',
    'Separable verbs',
    'Verbs with a preposition',
    'Collocations',
  ])
  await userEvent.selectOptions(kinds, 'Verbs with a preposition')
  await waitFor(() => expect(calls.map((call) => call.path)).toContain('/phrases?kind=VERB_PREPOSITION&language=de'))

  await userEvent.click(screen.getByText('Add a phrase'))
  const form = within(screen.getByRole('form', { name: 'Add a phrase' }))
  await userEvent.type(form.getByLabelText('Phrase'), 'herumfeilen')
  await userEvent.type(form.getByLabelText('Definition'), 'To polish.')
  await userEvent.type(form.getByLabelText('Example sentence'), 'Er feilt daran herum.')
  await userEvent.click(form.getByRole('button', { name: 'Save' }))
  await screen.findByRole('heading', { name: 'herumfeilen' })
  expect(calls.find((call) => call.method === 'POST')!.body).toMatchObject({
    language: 'de',
    kind: 'SEPARABLE_VERB',
    text: 'herumfeilen',
  })
})

test('the German library has one source and no filter for conversations', async () => {
  const source = {
    id: 'tatoeba-de',
    name: 'Tatoeba',
    type: 'SENTENCE',
    licence: 'CC BY 2.0 FR',
    licenceUrl: '#',
    homepage: '#',
    state: 'READY',
    items: 1,
  }
  fakeBackend({
    'GET /library?language=de': { sources: [source], topics: [{ id: 'travel', name: 'Travel' }], waiting: 0, analyzing: false },
    'GET /library/items?language=de': page([]),
    'GET /rules?language=de': [],
    'GET /collections?language=de': [],
  })
  open('/library')
  await screen.findByText(/Find German sentences by topic/)
  await screen.findByRole('combobox', { name: 'Topic' })
  expect(screen.queryByRole('combobox', { name: 'Type' })).toBeNull()
})
