import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { resetCsrfToken } from '../api'
import { jsonResponse, mockApi, recipient, transfer } from '../test-utils'
import { TransferTable } from './TransferTable'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  resetCsrfToken()
})

it('renders a Cancel button only on PENDING rows', async () => {
  mockApi(() => jsonResponse(200, [
    transfer(4, 'FAILED'),
    transfer(3, 'PENDING'),
    transfer(2, 'PAID'),
    transfer(1, 'CANCELLED'),
  ]))
  render(<TransferTable recipients={[recipient(1, 'Nyasha Moyo')]} refreshKey={0} onChanged={vi.fn()} />)

  const cancelButtons = await screen.findAllByRole('button', { name: /^Cancel transfer/ })
  expect(cancelButtons).toHaveLength(1)

  // Check every data row: a button if and only if the row is Pending.
  const dataRows = screen.getAllByRole('row').slice(1) // skip the header row
  expect(dataRows).toHaveLength(4)
  for (const row of dataRows) {
    const isPending = within(row).queryByText('Pending') !== null
    const hasCancel = within(row).queryByRole('button', { name: /^Cancel transfer/ }) !== null
    expect(hasCancel).toBe(isPending)
  }
})

it('names a recipient that has since been removed instead of showing an id', async () => {
  mockApi(() => jsonResponse(200, [transfer(1, 'PAID')]))
  render(<TransferTable recipients={[]} refreshKey={0} onChanged={vi.fn()} />)

  expect(await screen.findByText('Removed recipient')).toBeDefined()
})
