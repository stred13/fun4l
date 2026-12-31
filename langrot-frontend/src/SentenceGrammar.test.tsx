import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, open, rule, sentence, text } from './test-backend'

// US-2

const first = 'If I had 😀 known, I would have come.'
const analyzed = text({
  sentences: [
    sentence(first, {
      id: 1,
      rules: [
        rule('Past perfect', first, 'had', 'known'),
        rule('Third conditional', first, 'If', 'had', 'known', 'would', 'have', 'come'),
      ],
    }),
    sentence('Good morning!', { id: 2 }),
  ],
})

const marked = () => [...document.querySelectorAll('mark')].map((mark) => mark.textContent)
const panel = () => within(screen.getByRole('complementary', { name: 'Details' }))

test('lists all rules and highlights words that are not next to each other', async () => {
  fakeBackend({ 'GET /texts/1': analyzed })
  open('/texts/1')
  const pastPerfect = await screen.findByRole('button', { name: /^Past perfect/ })
  screen.getByRole('button', { name: /^Third conditional/ })
  expect(marked()).toEqual([])

  await userEvent.click(pastPerfect)
  expect(marked()).toEqual(['had', 'known'])
  expect(pastPerfect.getAttribute('aria-pressed')).toBe('true')
  panel().getByText('Matching words: had, known')

  await userEvent.click(screen.getByRole('button', { name: /^Third conditional/ }))
  expect(marked()).toEqual(['If', 'had', 'known', 'would', 'have', 'come'])
})

test('says when a sentence has no rules', async () => {
  fakeBackend({ 'GET /texts/1': analyzed })
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: /Good morning/ }))
  panel().getByText('No grammar rule was found in this sentence.')
})

test('works with the keyboard and opens the sentence of a link', async () => {
  fakeBackend({ 'GET /texts/1': analyzed })
  open('/texts/1?sentence=2')
  await screen.findByText('No grammar rule was found in this sentence.')
  screen.getByRole('button', { name: /If I had/ }).focus()
  await userEvent.keyboard('{Enter}')
  panel().getByRole('button', { name: /^Past perfect/ }).focus()
  await userEvent.keyboard(' ')
  expect(marked()).toEqual(['had', 'known'])
})
