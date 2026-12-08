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
  expect(idempotencyKeyOf(init)).toMatch(/^[0-9a-f-]{36}$/)
})

it('reuses the same Idempotency-Key when the user retries after a network failure', async () => {
  const fetchMock = vi
    .fn()
    .mockRejectedValueOnce(new TypeError('Failed to fetch')) // the request never got an answer
    .mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          id: 13, customerId: 1, recipientId: 1, amount: 100, fee: 3, total: 103,
          currency: 'USD', status: 'PENDING', createdAt: '2026-12-08T09:15:02Z',
        }),
        { status: 201, headers: { 'Content-Type': 'application/json' } },
      ),
    )
  vi.stubGlobal('fetch', fetchMock)
  render(
    <TransferForm
      customerId={1}
      recipients={[{ id: 1, fullName: 'Nyasha Moyo', countryCode: 'ZW' }]}
      onCreated={vi.fn()}
    />,
  )

  fireEvent.change(screen.getByLabelText('Amount (USD)'), { target: { value: '100' } })
  fireEvent.click(screen.getByRole('button', { name: 'Send transfer' }))
  await screen.findByRole('alert') // "Failed to fetch" banner

  fireEvent.click(screen.getByRole('button', { name: 'Send transfer' }))
  await screen.findByRole('status') // success message

  const [, firstInit] = fetchMock.mock.calls[0] as [string, RequestInit]
  const [, retryInit] = fetchMock.mock.calls[1] as [string, RequestInit]
  expect(idempotencyKeyOf(firstInit)).toBeDefined()
  expect(idempotencyKeyOf(retryInit)).toBe(idempotencyKeyOf(firstInit))
})

function idempotencyKeyOf(init: RequestInit): string | undefined {
  return (init.headers as Record<string, string>)['Idempotency-Key']
}
