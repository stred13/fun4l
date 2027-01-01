import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { fakeBackend, openCollection, page, Problem, text } from './test-backend'

// US-9

const file = new File(['#separator:tab\n#html:false\nIt rains.\tweather'], 'notes.txt', { type: 'text/plain' })
const nothing = { added: 0, updated: 0, skipped: 0, collections: [], problems: [] }

async function importFile() {
  await userEvent.click(screen.getByText('Import from Anki'))
  await userEvent.upload(screen.getByLabelText('File'), file)
  await userEvent.click(screen.getByRole('button', { name: 'Import all' }))
}

test('imports a file, shows the result and follows the analysis', async () => {
  const collections = [
    { id: 1, name: 'Default collection', added: 1 },
    { id: 4, name: 'English::Film', added: 1 },
  ]
  let imported = false
  let polls = 0
  const calls = fakeBackend({
    'GET /texts?collectionId=1&page=0': () => page(imported ? [text({ content: 'Imported text' })] : []),
    'GET /texts/pending': () => (imported && polls++ === 0 ? { pending: 2, running: true } : { pending: 0, running: false }),
    'POST /texts/import': () => {
      imported = true
      return { added: 2, updated: 1, skipped: 3, collections, problems: [{ line: 5, message: 'The first field is empty.' }] }
    },
  })
  await openCollection()
  await importFile()
  await screen.findByText(/2 cards added, 1 updated, 3 skipped/)
  screen.getByText('Line 5: The first field is empty.')
  const film = screen.getByRole('link', { name: 'English::Film' })
  expect(film.getAttribute('href')).toBe('/collections/4')
  await screen.findByRole('link', { name: 'Imported text' })
  await screen.findByText(/Analyzing in the background: 2 cards left/)
  await waitFor(() => expect(screen.queryByText(/Analyzing in the background/)).toBeNull(), { timeout: 3000 })

  const form = calls.find((call) => call.method === 'POST')?.body as FormData
  expect((form.get('file') as File).name).toBe('notes.txt')
  expect(form.get('duplicates')).toBe('SKIP')
  expect(form.get('collectionId')).toBe('1')
})

test('sends the choice for texts that I already have', async () => {
  const calls = fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]), 'POST /texts/import': nothing })
  await openCollection()
  await userEvent.click(screen.getByText('Import from Anki'))
  await userEvent.click(screen.getByLabelText(/^Update its note/))
  await userEvent.upload(screen.getByLabelText('File'), file)
  await userEvent.click(screen.getByRole('button', { name: 'Import all' }))
  await screen.findByText(/Import finished/)
  await userEvent.click(screen.getByLabelText(/^Add it again/))
  await userEvent.click(screen.getByRole('button', { name: 'Import all' }))
  await waitFor(() =>
    expect(
      calls.filter((call) => call.method === 'POST').map((call) => (call.body as FormData).get('duplicates')),
    ).toEqual(['UPDATE', 'ADD']),
  )
})

test('explains what is wrong with a file', async () => {
  const calls = fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'POST /texts/import': new Problem(400, 'The file is not saved as UTF-8.'),
  })
  await openCollection()
  await userEvent.click(screen.getByText('Import from Anki'))
  await userEvent.click(screen.getByRole('button', { name: 'Import all' }))
  expect((await screen.findByRole('alert')).textContent).toBe('Choose a file first.')
  expect(calls.some((call) => call.method === 'POST')).toBe(false)
  await userEvent.upload(screen.getByLabelText('File'), file)
  await userEvent.click(screen.getByRole('button', { name: 'Import all' }))
  await waitFor(() => expect(screen.getByRole('alert').textContent).toBe('The file is not saved as UTF-8.'))
})

test('one button analyzes all waiting texts', async () => {
  let started = false
  fakeBackend({
    'GET /texts?collectionId=1&page=0': page([]),
    'GET /texts/pending': () => ({ pending: started ? 0 : 4, running: false }),
    'POST /texts/pending/analyze': () => {
      started = true
      return { pending: 4, running: true }
    },
  })
  await openCollection()
  await screen.findByText('4 cards not analyzed yet.')
  await userEvent.click(screen.getByRole('button', { name: 'Analyze all' }))
  await waitFor(() => expect(screen.queryByRole('button', { name: 'Analyze all' })).toBeNull())
})
