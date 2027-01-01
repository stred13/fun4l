import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, open, page, sentence, text } from './test-backend'

// US-8

const corrected = text({ note: 'old', source: 'film', hasCorrections: true })

async function edit() {
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'Edit' }))
}

test('edits the note and source without touching the text', async () => {
  const calls = fakeBackend({ 'GET /texts/1': corrected, 'PATCH /texts/1': { ...corrected, note: 'new', source: null } })
  await edit()
  const note = screen.getByLabelText('Note (optional)')
  await userEvent.clear(note)
  await userEvent.type(note, 'new')
  await userEvent.clear(screen.getByLabelText('Source (optional)'))
  expect(screen.getByRole('status').textContent).toBe('')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await screen.findByText('new')
  expect(calls.at(-1)?.body).toEqual({ note: 'new', source: '' })
})

test('warns that a new text loses the corrections', async () => {
  const calls = fakeBackend({
    'GET /texts/1': corrected,
    'PATCH /texts/1': text({ content: 'It snows.', sentences: [sentence('It snows.', { id: 2 })] }),
  })
  await edit()
  await userEvent.type(screen.getByLabelText('Text'), ' Hard.')
  expect(screen.getByRole('status').textContent).toContain('your corrections on it will be lost')
  await userEvent.click(screen.getByRole('button', { name: 'Save and analyze again' }))
  await screen.findByText('It snows.')
  expect(calls.at(-1)?.body).toEqual({ content: 'It rains. Hard.', note: 'old', source: 'film' })
})

test('deletes a text only after a confirmation', async () => {
  const calls = fakeBackend({ 'GET /texts/1': corrected, 'DELETE /texts/1': undefined, 'GET /texts?collectionId=1&page=0': page([]) })
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  open('/texts/1')
  await userEvent.click(await screen.findByRole('button', { name: 'Delete' }))
  expect(calls.some((call) => call.method === 'DELETE')).toBe(false)

  confirm.mockReturnValue(true)
  await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
  await waitFor(() => expect(window.location.pathname).toBe('/collections/1'))
  await screen.findByText(/has no texts yet/)
})
