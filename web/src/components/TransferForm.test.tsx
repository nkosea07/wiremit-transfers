import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { mockFetch } from '../test-utils'
import { TransferForm } from './TransferForm'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

it('shows the amount error from a 400 response under the amount field', async () => {
  const fetchMock = mockFetch(400, {
    title: 'Invalid request',
    status: 400,
    detail: 'One or more fields are invalid',
    errors: { amount: 'amount must be between 10.00 and 1000.00 USD' },
  })
  const onCreated = vi.fn()
  render(
    <TransferForm
      customerId={1}
      recipients={[{ id: 1, fullName: 'Nyasha Moyo', countryCode: 'ZW' }]}
      onCreated={onCreated}
    />,
  )

  fireEvent.change(screen.getByLabelText('Amount (USD)'), { target: { value: '5' } })
  fireEvent.click(screen.getByRole('button', { name: 'Send transfer' }))

  // The server's message appears, attached to the amount input.
  const message = await screen.findByText('amount must be between 10.00 and 1000.00 USD')
  const amountInput = screen.getByLabelText('Amount (USD)')
  expect(amountInput.getAttribute('aria-describedby')).toBe(message.id)
  expect(amountInput.getAttribute('aria-invalid')).toBe('true')

  // It was a field error, so there is no banner, and nothing was created.
  expect(screen.queryByRole('alert')).toBeNull()
  expect(onCreated).not.toHaveBeenCalled()

  // The form sent what the user chose.
  const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
  expect(url).toBe('/api/transfers')
  expect(init.method).toBe('POST')
  expect(JSON.parse(init.body as string)).toEqual({ customerId: 1, recipientId: 1, amount: 5 })
})
