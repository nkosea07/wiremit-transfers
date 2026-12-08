import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { mockFetch } from '../test-utils'
import type { Transfer, TransferStatus } from '../types'
import { TransferTable } from './TransferTable'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

function transfer(id: number, status: TransferStatus): Transfer {
  return {
    id,
    customerId: 1,
    recipientId: 1,
    amount: 100,
    fee: 3,
    total: 103,
    currency: 'USD',
    status,
    createdAt: '2026-12-08T09:15:02Z',
  }
}

it('renders a Cancel button only on PENDING rows', async () => {
  mockFetch(200, [
    transfer(4, 'FAILED'),
    transfer(3, 'PENDING'),
    transfer(2, 'PAID'),
    transfer(1, 'CANCELLED'),
  ])
  render(
    <TransferTable
      customerId={1}
      recipients={[{ id: 1, fullName: 'Nyasha Moyo', countryCode: 'ZW' }]}
      refreshKey={0}
      onChanged={vi.fn()}
    />,
  )

  const cancelButtons = await screen.findAllByRole('button', { name: 'Cancel' })
  expect(cancelButtons).toHaveLength(1)

  // Check every data row: a button if and only if the row is Pending.
  const dataRows = screen.getAllByRole('row').slice(1) // skip the header row
  expect(dataRows).toHaveLength(4)
  for (const row of dataRows) {
    const isPending = within(row).queryByText('Pending') !== null
    const hasCancel = within(row).queryByRole('button', { name: 'Cancel' }) !== null
    expect(hasCancel).toBe(isPending)
  }
})
