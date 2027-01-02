import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test, vi } from 'vitest'
import { fakeBackend, mine, open, page, Problem, text } from './test-backend'

// US-16

const work = { id: 2, name: 'Work', isDefault: false, texts: 1 }

test('the front page shows my collections, and I can create one', async () => {
  let taken = true
  const calls = fakeBackend({
    'GET /collections': [{ ...mine, texts: 5 }, work],
    'POST /collections': () => (taken ? new Problem(409, 'You already have a collection “Film”.') : { ...work, id: 3, name: 'Film' }),
    'GET /collections/3': { ...work, id: 3, name: 'Film', texts: 0 },
    'GET /texts?collectionId=3&page=0': page([]),
  })
  open('/')
  expect((await screen.findByRole('link', { name: 'My texts' })).getAttribute('href')).toBe('/collections/1')
  screen.getByText(/^5 cards/)
  screen.getByText('1 card')
  expect(screen.getByRole('link', { name: 'Collections' }).getAttribute('aria-current')).toBe('page')
  await userEvent.click(screen.getByRole('button', { name: 'Create' }))
  await screen.findByText('Write a name first.')
  await userEvent.type(screen.getByRole('textbox', { name: 'New collection' }), 'Film')
  await userEvent.click(screen.getByRole('button', { name: 'Create' }))
  await screen.findByText('You already have a collection “Film”.')
  taken = false
  await userEvent.click(screen.getByRole('button', { name: 'Create' }))
  await screen.findByRole('heading', { name: 'Film' })
  await screen.findByText(/has no cards yet/)
  expect(calls.find((call) => call.method === 'POST')!.body).toEqual({ name: 'Film', language: 'en' })
})

const opened = {
  'GET /collections/2': work,
  'GET /texts?collectionId=2&page=0': page([text({ content: 'Dear team' })]),
  'GET /collections': [mine, work],
}

test('a collection shows its texts and can be renamed', async () => {
  fakeBackend({ ...opened, 'PATCH /collections/2': { ...work, name: 'Office' } })
  open('/collections/2')
  await screen.findByRole('link', { name: 'Dear team' })
  await userEvent.click(screen.getByRole('button', { name: 'Rename' }))
  const form = within(screen.getByRole('form', { name: 'Rename collection' }))
  await userEvent.clear(form.getByLabelText('Name'))
  await userEvent.type(form.getByLabelText('Name'), 'Office')
  await userEvent.click(form.getByRole('button', { name: 'Save' }))
  await screen.findByRole('heading', { name: 'Office' })
})

test('deleting a collection asks what happens to its texts', async () => {
  const calls = fakeBackend({
    ...opened,
    'DELETE /collections/2?texts=MOVE': undefined,
    'DELETE /collections/2?texts=DELETE': new Problem(500, 'Something went wrong.'),
  })
  const deletions = () => calls.filter((call) => call.method === 'DELETE').map((call) => call.path)
  open('/collections/2')
  await screen.findByRole('link', { name: 'Dear team' })
  await userEvent.click(screen.getByRole('button', { name: 'Delete collection' }))
  screen.getByText(/It has 1 card\./)
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
  await userEvent.click(screen.getByRole('button', { name: 'Delete the cards too' }))
  expect(deletions()).toEqual([])
  confirm.mockReturnValue(true)
  await userEvent.click(screen.getByRole('button', { name: 'Delete the cards too' }))
  await screen.findByText('Something went wrong.')
  await userEvent.click(screen.getByRole('button', { name: 'Keep the cards in the default collection' }))
  await screen.findByRole('heading', { name: 'Collections' })
  expect(deletions()).toEqual(['/collections/2?texts=DELETE', '/collections/2?texts=MOVE'])
})

test('the default collection cannot be deleted', async () => {
  fakeBackend({ 'GET /texts?collectionId=1&page=0': page([]) })
  open('/collections/1')
  await screen.findByRole('button', { name: 'Rename' })
  expect(screen.queryByRole('button', { name: 'Delete collection' })).toBeNull()
})

test('a text can move to another collection', async () => {
  const calls = fakeBackend({
    'GET /collections': [mine, work],
    'GET /texts/1': text(),
    'PATCH /texts/1': text({ collection: { id: 2, name: 'Work' } }),
  })
  open('/texts/1')
  await screen.findByRole('link', { name: '← My texts' })
  await userEvent.click(screen.getByRole('button', { name: 'Edit' }))
  await screen.findByRole('option', { name: 'Work' })
  await userEvent.selectOptions(screen.getByLabelText('Collection'), 'Work')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect((await screen.findByRole('link', { name: '← Work' })).getAttribute('href')).toBe('/collections/2')
  expect(calls.find((call) => call.method === 'PATCH')!.body).toEqual({ note: '', source: '', collectionId: 2 })
})
