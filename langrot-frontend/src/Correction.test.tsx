import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, open, Problem, rule, sentence, text } from './test-backend'

// US-3

const body = 'He gave up smoking.'
const pastSimple = rule('Past simple', body, 'gave')
const comparative = rule('Comparative', body, 'smoking')
const phrasalVerb = { ...rule('Phrasal verb', body, 'gave', 'up'), origin: 'MANUAL' as const }
const words = [
  { start: 3, end: 7, form: 'gave', lemma: 'give', pos: 'VERB', features: '' },
  { start: 8, end: 10, form: 'up', lemma: 'up', pos: 'ADP', features: '' },
]
const catalog = [pastSimple, comparative, phrasalVerb].map((r) => ({
  id: r.ruleId,
  name: r.name,
  structure: r.structure,
  level: 'A1',
  basic: false,
  category: 'Tenses',
  subcategory: 'Past',
}))

/** A backend that remembers the corrections. */
function backend(more = {}) {
  let rules = [pastSimple, comparative]
  return fakeBackend({
    'GET /texts/1': () => text({ sentences: [sentence(body, { id: 5, words, rules })] }),
    'GET /rules': catalog,
    'DELETE /sentences/5/rules/comparative': () => void (rules = rules.filter((r) => r !== comparative)),
    'POST /sentences/5/rules': () => {
      rules = [...rules, phrasalVerb]
      return phrasalVerb
    },
    ...more,
  })
}

test('removes a wrong rule', async () => {
  backend()
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'Remove Comparative' }))
  await waitFor(() => expect(screen.queryByText('Comparative')).toBeNull())
  screen.getByText('Past simple')
})

test('adds a missing rule from the catalog and shows who added each rule', async () => {
  const calls = backend()
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'Add a missing rule' }))
  const select = await screen.findByLabelText('Rule')
  // Rules that the sentence already has are not offered.
  expect([...select.querySelectorAll('option')].map((o) => o.textContent)).toEqual(['Choose a rule', 'Phrasal verb'])
  await userEvent.selectOptions(select, 'Phrasal verb')
  await userEvent.click(screen.getByLabelText('up'))
  await userEvent.click(screen.getByLabelText('gave'))
  await userEvent.click(screen.getByRole('button', { name: 'Add rule' }))

  await screen.findByText('Added by you')
  expect(screen.getAllByText('Found by the app')).toHaveLength(2)
  expect([...document.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['gave', 'up'])
  expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
    ruleId: 'phrasal-verb',
    matches: [
      [
        { start: 3, end: 7 },
        { start: 8, end: 10 },
      ],
    ],
  })
})

test('shows an error when a correction fails', async () => {
  backend({ 'DELETE /sentences/5/rules/comparative': new Problem(404, 'There is no sentence with id 5.') })
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'Remove Comparative' }))
  expect((await screen.findByRole('alert')).textContent).toBe('There is no sentence with id 5.')
})
