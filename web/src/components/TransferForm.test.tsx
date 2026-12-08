import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { resetCsrfToken } from '../api'
import { apiCalls, header, jsonResponse, mockApi, recipient, TEST_CSRF, transfer } from '../test-utils'
import { TransferForm } from './TransferForm'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  resetCsrfToken()
})

function renderForm() {
  render(<TransferForm recipients={[recipient(1, 'Nyasha Moyo')]} onCreated={vi.fn()} onAddRecipient={vi.fn()} />)
}

it('shows the amount error from a 400 response under the amount field', async () => {
  const fetchMock = mockApi(() => jsonResponse(400, {
    title: 'Invalid request',
    status: 400,
    detail: 'One or more fields are invalid',
    errors: { amount: 'amount must be between 10.00 and 1000.00 USD' },
  }))
  renderForm()

  fireEvent.change(screen.getByLabelText('Amount (USD)'), { target: { value: '5' } })
  fireEvent.click(screen.getByRole('button', { name: 'Send transfer' }))

  // The server's message appears, attached to the amount input.
  const message = await screen.findByText('amount must be between 10.00 and 1000.00 USD')
  const amountInput = screen.getByLabelText('Amount (USD)')
  expect(amountInput.getAttribute('aria-describedby')).toBe(message.id)
  expect(amountInput.getAttribute('aria-invalid')).toBe('true')
  expect(screen.queryByRole('alert')).toBeNull() // a field error, not a banner

  // The form sent what the user chose, with the CSRF token and an idempotency key.
  const [[url, init]] = apiCalls(fetchMock)
  expect(url).toBe('/api/account/transfers')
  expect(init.method).toBe('POST')
  expect(JSON.parse(init.body as string)).toEqual({ recipientId: 1, amount: 5 })
  expect(header(init, TEST_CSRF.headerName)).toBe(TEST_CSRF.token)
  expect(header(init, 'Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
})

it('reuses the same Idempotency-Key when the user retries after a network failure', async () => {
  let attempt = 0
  const fetchMock = mockApi(() => {
    attempt += 1
    if (attempt === 1) throw new TypeError('Failed to fetch') // the request never got an answer
    return jsonResponse(201, transfer(13, 'PENDING'))
  })
  renderForm()

  fireEvent.change(screen.getByLabelText('Amount (USD)'), { target: { value: '100' } })
  fireEvent.click(screen.getByRole('button', { name: 'Send transfer' }))
  await screen.findByRole('alert')

  fireEvent.click(screen.getByRole('button', { name: 'Send transfer' }))
  expect(await screen.findByRole('status')).toHaveProperty('textContent',
    expect.stringContaining('Transfer #13 recorded as pending'))

  const [[, first], [, retry]] = apiCalls(fetchMock)
  expect(header(first, 'Idempotency-Key')).toBeDefined()
  expect(header(retry, 'Idempotency-Key')).toBe(header(first, 'Idempotency-Key'))
})

it('asks for a recipient first when there are none', () => {
  const onAddRecipient = vi.fn()
  render(<TransferForm recipients={[]} onCreated={vi.fn()} onAddRecipient={onAddRecipient} />)

  expect(screen.queryByRole('button', { name: 'Send transfer' })).toBeNull()
  fireEvent.click(screen.getByRole('button', { name: 'Go to recipients' }))
  expect(onAddRecipient).toHaveBeenCalled()
})
