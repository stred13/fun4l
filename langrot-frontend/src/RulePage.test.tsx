import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, open, page, rule, sentence, text } from './test-backend'

// US-4

const body = 'The house was finally built.'
const passive = {
  id: 'passive',
  name: 'Passive',
  structure: 'be + past participle',
  level: 'B1',
  basic: false,
  category: 'Passive and causative',
  subcategory: null,
  explanationEn: 'The action matters.',
  explanationVi: 'Hành động quan trọng.',
}
const example = (id: number, more = {}) => ({
  sentenceId: id,
  textId: 10 + id,
  text: body,
  note: null,
  matches: rule('Passive', body, 'was', 'built').matches,
  ...more,
})

test('the catalog shows the number of examples and links to the rule', async () => {
  fakeBackend({ 'GET /rules': [{ ...passive, exampleCount: 12 }] })
  open('/rules')
  const row = within((await screen.findByRole('link', { name: 'Passive' })).closest('tr')!)
  row.getByText('12')
  expect(screen.getByRole('link', { name: 'Passive' }).getAttribute('href')).toBe('/rules/passive')
})

test('shows both explanations and my highlighted examples with their note', async () => {
  fakeBackend({
    'GET /rules/passive': passive,
    'GET /rules/passive/sentences?page=0': page([example(1, { note: 'from the museum' })]),
    'GET /texts/11': text({ sentences: [sentence('First.', { id: 9 }), sentence(body, { id: 1 })] }),
  })
  open('/rules/passive')
  await screen.findByText('The action matters.')
  expect(screen.getByText('Hành động quan trọng.').closest('[lang]')?.getAttribute('lang')).toBe('vi')
  await screen.findByText('from the museum')
  expect([...document.querySelectorAll('mark')].map((mark) => mark.textContent)).toEqual(['was', 'built'])

  await userEvent.click(screen.getByRole('link', { name: /Open the full text/ }))
  const opened = await screen.findByRole('button', { name: `Show the grammar of: ${body}` })
  expect(opened.getAttribute('aria-pressed')).toBe('true')
})

test('shows more examples on the next page', async () => {
  fakeBackend({
    'GET /rules/passive': passive,
    'GET /rules/passive/sentences?page=0': page([example(1)], { totalPages: 2 }),
    'GET /rules/passive/sentences?page=1': page([example(2, { note: 'second page' })], { page: 1, totalPages: 2 }),
  })
  open('/rules/passive')
  await userEvent.click(await screen.findByRole('link', { name: 'Next →' }))
  await screen.findByText('second page')
})

test('edits both explanations', async () => {
  const calls = fakeBackend({
    'GET /rules/passive': passive,
    'GET /rules/passive/sentences?page=0': page([]),
    'PATCH /rules/passive': (call: { body: unknown }) => ({ ...passive, ...(call.body as object) }),
  })
  open('/rules/passive')
  await userEvent.click(await screen.findByRole('button', { name: 'Edit explanations' }))
  const english = screen.getByLabelText('English')
  await userEvent.clear(english)
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect((await screen.findByRole('alert')).textContent).toContain('need some text')

  await userEvent.type(english, 'Mine')
  await userEvent.clear(screen.getByLabelText('Tiếng Việt'))
  await userEvent.type(screen.getByLabelText('Tiếng Việt'), 'Của tôi')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByText('Của tôi')
  screen.getByText('Mine')
  expect(calls.at(-1)?.body).toEqual({ explanationEn: 'Mine', explanationVi: 'Của tôi' })
})
