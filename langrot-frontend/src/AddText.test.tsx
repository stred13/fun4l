import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, open, page, Problem, sentence, text } from './test-backend'

// US-1

test('saves a text with its note and source and shows its sentences', async () => {
  const saved = text({ id: 7, note: 'weather', sentences: [sentence('It rains.'), sentence('We stay.', { id: 2 })] })
  const calls = fakeBackend({ 'GET /texts?page=0': page([]), 'POST /texts': saved, 'GET /texts/7': saved })
  open('/')
  await userEvent.type(screen.getByLabelText('Text'), 'It rains. We stay.')
  await userEvent.type(screen.getByLabelText('Note (optional)'), 'weather')
  await userEvent.type(screen.getByLabelText('Source (optional)'), 'a friend')
  await userEvent.click(screen.getByRole('button', { name: 'Save and analyze' }))

  await screen.findByText('We stay.')
  screen.getByText('It rains.')
  screen.getByText('weather')
  expect(window.location.pathname).toBe('/texts/7')
  expect(calls.find((call) => call.method === 'POST')?.body).toEqual({
    content: 'It rains. We stay.',
    note: 'weather',
    source: 'a friend',
  })
})

test('rejects a blank or too long text with a clear message', async () => {
  const calls = fakeBackend({ 'GET /texts?page=0': page([]) })
  open('/')
  await userEvent.type(screen.getByLabelText('Text'), '   ')
  await userEvent.click(screen.getByRole('button', { name: 'Save and analyze' }))
  expect((await screen.findByRole('alert')).textContent).toBe('Enter a text first.')

  await userEvent.click(screen.getByLabelText('Text'))
  await userEvent.paste('a'.repeat(10_001))
  await userEvent.click(screen.getByRole('button', { name: 'Save and analyze' }))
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
    'GET /texts?page=0': page([text({ content: 'New text' })], { totalPages: 2 }),
    'GET /texts?page=1': page([text({ content: 'Old text' })], { page: 1, totalPages: 2 }),
  })
  open('/texts')
  await screen.findByRole('link', { name: 'New text' })
  await userEvent.click(screen.getByRole('link', { name: 'Next →' }))
  await screen.findByRole('link', { name: 'Old text' })
  screen.getByText('Page 2 of 2')
})

test('says when the backend is not running', async () => {
  fakeBackend({})
  open('/')
  expect((await screen.findByRole('alert')).textContent).toContain('cannot be reached')
})
