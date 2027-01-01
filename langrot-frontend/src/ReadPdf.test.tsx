import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, openCollection, page, Problem, text } from './test-backend'

// US-13

const file = new File(['%PDF-'], 'story.pdf', { type: 'application/pdf' })
const choose = () => userEvent.upload(screen.getByLabelText('Read a PDF file (optional)'), file)
const field = (name: string) => screen.getByLabelText(name) as HTMLTextAreaElement
const long = 'It rains. '.repeat(1500)

test('puts the text of a PDF into the form without saving it', async () => {
  const saved = text({ id: 7 })
  const calls = fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'POST /texts/read-pdf': { text: 'It rains.\n\nWe stay.', pages: 2 },
    'POST /texts': saved,
    'GET /texts/7': saved,
  })
  await openCollection()
  await choose()
  await screen.findByText(/Read 2 pages of story.pdf/)
  expect(field('Text').value).toBe('It rains.\n\nWe stay.')
  expect(field('Source (optional)').value).toBe('story.pdf')
  const posts = calls.filter((call) => call.method === 'POST')
  expect(posts.map((call) => call.path)).toEqual(['/texts/read-pdf'])
  expect(((posts[0]?.body as FormData).get('file') as File).name).toBe('story.pdf')

  await userEvent.type(field('Text'), ' Yes.')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(window.location.pathname).toBe('/texts/7'))
  expect(calls.find((call) => call.path === '/texts' && call.method === 'POST')?.body).toEqual({
    content: 'It rains.\n\nWe stay. Yes.',
    note: '',
    source: 'story.pdf',
    collectionId: 1,
  })
})

test('asks before it replaces a text, and keeps my source', async () => {
  const calls = fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]), 'POST /texts/read-pdf': { text: 'New.', pages: 1 } })
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  await openCollection()
  await userEvent.type(field('Text'), 'Mine')
  await userEvent.type(field('Source (optional)'), 'a book')
  await choose()
  expect(calls.some((call) => call.method === 'POST')).toBe(false)
  confirm.mockReturnValue(true)
  await choose()
  await screen.findByText(/Read 1 page of/)
  expect(field('Text').value).toBe('New.')
  expect(field('Source (optional)').value).toBe('a book')
  confirm.mockRestore()
})

test('a long text is saved as several texts, and Analyze shows its start', async () => {
  let saved = false
  const calls = fakeBackend({
    'GET /texts?collectionId=1&page=0': () => page(saved ? [text({ content: 'First part' })] : []),
    'POST /texts/read-pdf': { text: long, pages: 9 },
    'POST /texts/preview': { sentences: [{ text: 'It rains.', words: [], rules: [], phrases: [] }] },
    'POST /texts/parts': () => {
      saved = true
      return { parts: 2 }
    },
  })
  await openCollection()
  await choose()
  await screen.findByText(/splits it into several cards/)
  await userEvent.click(screen.getByRole('button', { name: 'Analyze' }))
  await screen.findByText(/analysis of the first [\d,]+ characters/)
  const part = (calls.find((call) => call.path === '/texts/preview')?.body as { content: string }).content
  expect(part.length).toBeLessThanOrEqual(10_000)
  expect(part.length).toBeGreaterThan(9_900)
  expect(part.endsWith('.')).toBe(true)

  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByText('Saved as 2 cards.')
  await screen.findByRole('link', { name: 'First part' })
  expect(field('Text').value).toBe('')
  // A text that I paste myself still has the normal limit.
  fireEvent.change(field('Text'), { target: { value: long } })
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect((await screen.findByRole('alert')).textContent).toContain('10,000')
})

test('says why a PDF cannot be read and keeps the form', async () => {
  fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]), 'POST /texts/read-pdf': new Problem(400, 'The PDF has a password.') })
  await openCollection()
  await choose()
  expect((await screen.findByRole('alert')).textContent).toBe('The PDF has a password.')
  expect(field('Source (optional)').value).toBe('')
})
