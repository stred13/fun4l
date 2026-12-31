import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, open, page, sentence, text } from './test-backend'

// US-12

vi.mock('./GraphCanvas', () => ({ GraphCanvas: () => null }))

const summary = (id: string, name: string, category: string, subcategory: string | null) => ({
  id, name, structure: '', level: 'A1', basic: false, category, subcategory, exampleCount: 2,
})
const rules = [
  summary('present-simple', 'Present simple', 'Tenses', 'Present'),
  summary('past-simple', 'Past simple', 'Tenses', 'Past'),
  summary('used-to', 'Used to', 'Tenses', 'Past'),
  summary('passive', 'Passive', 'Passive and causative', null),
]
const groupsOf = (select: HTMLElement) =>
  [...select.querySelectorAll('optgroup')].map((g) => `${g.label} = ${[...g.children].map((o) => o.textContent).join(', ')}`)
const grouped = [
  'Tenses: Present = Present simple',
  'Tenses: Past = Past simple, Used to',
  'Passive and causative = Passive',
]

test('the rules page has a heading for each category and subcategory', async () => {
  fakeBackend({ 'GET /rules': rules })
  open('/rules')
  const tenses = within(await screen.findByRole('region', { name: 'Tenses' }))
  expect(tenses.getAllByRole('heading').map((h) => h.textContent)).toEqual(['Tenses', 'Present', 'Past'])
  expect(within(tenses.getByRole('table', { name: 'Past' })).getAllByRole('link').map((l) => l.textContent)).toEqual([
    'Past simple',
    'Used to',
  ])
  expect(within(screen.getByRole('region', { name: 'Passive and causative' })).getAllByRole('heading')).toHaveLength(1)
})

test('the rule page shows the category', async () => {
  fakeBackend({
    'GET /rules/used-to': { ...rules[2], explanationEn: 'a', explanationVi: 'b' },
    'GET /rules/used-to/sentences?page=0': page([]),
  })
  open('/rules/used-to')
  await screen.findByText('Tenses › Past')
})

test('the graph groups its rules and says how many are selected in a category', async () => {
  const empty = { nodes: [], links: [], hidden: 0 }
  fakeBackend({
    'GET /rules': rules,
    'GET /graph/sentences?limit=50&rule=used-to': empty,
    'GET /graph/sentences?limit=50&rule=used-to&rule=past-simple': empty,
  })
  open('/graph?with=used-to')
  await userEvent.click(await screen.findByLabelText('Past simple (2)'))
  const summaryOfTenses = await screen.findByText('Tenses (2 selected)')
  expect((summaryOfTenses.closest('details') as HTMLDetailsElement).open).toBe(true)
  expect((screen.getByText('Passive and causative').closest('details') as HTMLDetailsElement).open).toBe(false)
  within(screen.getByRole('group', { name: 'Past' })).getByLabelText('Used to (2)')
})

test('the search filter and the list for a missing rule are grouped', async () => {
  fakeBackend({
    'GET /rules': rules,
    'GET /search?q=rain': { sentences: page([]), similarOnly: false, rules: [], vocabulary: [] },
    'GET /texts/1': text({ sentences: [sentence('It rains.')] }),
  })
  const first = open('/search?q=rain')
  const filter = await screen.findByLabelText('Only sentences with this rule')
  await vi.waitFor(() => expect(groupsOf(filter)).toEqual(grouped))
  first.unmount()
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'Add a missing rule' }))
  expect(groupsOf(await screen.findByLabelText('Rule'))).toEqual(grouped)
})
