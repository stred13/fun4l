import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { Pager } from './Pager'

const show = (page: number, totalPages: number) =>
  render(<Pager page={page} totalPages={totalPages} href={(p) => `/library?page=${p}`} />)
const numbers = () => screen.queryAllByRole('listitem').map((item) => item.textContent)

test('a short list has a link to every page', () => {
  show(1, 7)
  expect(numbers()).toEqual(['1', '2', '3', '4', '5', '6', '7'])
  expect(screen.getByRole('link', { name: 'Page 5' }).getAttribute('href')).toBe('/library?page=4')
  expect(screen.getByRole('link', { current: 'page' }).textContent).toBe('2')
  expect(screen.queryByLabelText('Go to page')).toBeNull()
})

test('a long list shows the first, the last and the nearest pages', () => {
  const { unmount } = show(99, 1612)
  expect(numbers()).toEqual(['1', '…98', '99', '100', '101', '102', '…1,612'])
  unmount()
  show(0, 1612)
  expect(numbers()).toEqual(['1', '2', '3', '…1,612'])
  expect(screen.queryByRole('link', { name: '← Previous' })).toBeNull()
})

test('goes to the page that I type, or to the nearest one that exists', async () => {
  show(0, 1612)
  const field = screen.getByLabelText('Go to page')
  const go = async (value: string) => {
    await userEvent.clear(field)
    if (value) await userEvent.type(field, value)
    await userEvent.click(screen.getByRole('button', { name: 'Go' }))
    return window.location.search
  }
  expect(await go('250')).toBe('?page=249')
  expect(await go('')).toBe('?page=249')
  expect(await go('99999')).toBe('?page=1611')
  expect(await go('0')).toBe('?page=0')
})

test('one page needs no links', () => {
  show(0, 1)
  expect(screen.queryByRole('navigation')).toBeNull()
})
