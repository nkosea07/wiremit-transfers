import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { resetCsrfToken } from '../api'
import { apiCalls, header, jsonResponse, mockApi, recipient, TEST_CSRF } from '../test-utils'
import { RecipientsPage } from './RecipientsPage'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  resetCsrfToken()
})

it('lists recipients with only the masked payout number', async () => {
  mockApi(() => jsonResponse(200, [recipient(1, 'Nyasha Moyo', '•••• 0011')]))
  render(<RecipientsPage />)

  const row = (await screen.findByText('Nyasha Moyo')).closest('li')!
  expect(within(row).getByText('•••• 0011')).toBeDefined()
  expect(within(row).getByText('number ending 0011')).toBeDefined() // what screen readers hear
  expect(within(row).getByText(/Zimbabwe/)).toBeDefined()
})

it('shows an empty state, then adds a recipient and reloads the list', async () => {
  let saved = false
  const fetchMock = mockApi((_url, init) => {
    if (init.method === 'POST') {
      saved = true
      return jsonResponse(201, recipient(7, 'Tatenda Moyo', '•••• 0012'))
    }
    return jsonResponse(200, saved ? [recipient(7, 'Tatenda Moyo', '•••• 0012')] : [])
  })
  render(<RecipientsPage />)

  expect(await screen.findByText(/You have no saved recipients yet/)).toBeDefined()

  fireEvent.click(screen.getByRole('button', { name: 'Add recipient' }))
  fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Tatenda Moyo' } })
  fireEvent.change(screen.getByLabelText('Country'), { target: { value: 'ZA' } })
  fireEvent.change(screen.getByLabelText('Mobile number'), { target: { value: '+27 82 000 0012' } })
  fireEvent.click(screen.getByRole('button', { name: 'Save recipient' }))

  expect(await screen.findByRole('status')).toHaveProperty('textContent', 'Tatenda Moyo was added.')
  expect(await screen.findByText('Tatenda Moyo')).toBeDefined()
  const post = apiCalls(fetchMock).find(([, init]) => init.method === 'POST')!
  expect(JSON.parse(post[1].body as string)).toEqual({ fullName: 'Tatenda Moyo', countryCode: 'ZA', phone: '+27 82 000 0012' })
  expect(header(post[1], TEST_CSRF.headerName)).toBe(TEST_CSRF.token)
})

it('shows the server’s field errors under the recipient fields', async () => {
  mockApi((_url, init) => init.method === 'POST'
    ? jsonResponse(400, { detail: 'One or more fields are invalid', errors: { phone: 'Enter the number in international format, e.g. +263771234567' } })
    : jsonResponse(200, []))
  render(<RecipientsPage />)
  await screen.findByText(/You have no saved recipients yet/)

  fireEvent.click(screen.getByRole('button', { name: 'Add recipient' }))
  fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Nyasha Moyo' } })
  fireEvent.change(screen.getByLabelText('Mobile number'), { target: { value: '0774' } })
  fireEvent.click(screen.getByRole('button', { name: 'Save recipient' }))

  const message = await screen.findByText('Enter the number in international format, e.g. +263771234567')
  expect(screen.getByLabelText('Mobile number').getAttribute('aria-describedby')).toContain(message.id)
})

it('asks for confirmation before removing a recipient', async () => {
  let removed = false
  const fetchMock = mockApi((_url, init) => {
    if (init.method === 'DELETE') {
      removed = true
      return jsonResponse(204)
    }
    return jsonResponse(200, removed ? [] : [recipient(1, 'Nyasha Moyo')])
  })
  render(<RecipientsPage />)

  fireEvent.click(await screen.findByRole('button', { name: 'Remove Nyasha Moyo' }))
  expect(apiCalls(fetchMock).some(([, init]) => init.method === 'DELETE')).toBe(false) // not yet

  const confirm = screen.getByRole('group', { name: 'Remove Nyasha Moyo?' })
  fireEvent.click(within(confirm).getByRole('button', { name: 'Remove' }))

  expect(await screen.findByText('Nyasha Moyo was removed.')).toBeDefined()
  const [url, init] = apiCalls(fetchMock).find(([, i]) => i.method === 'DELETE')!
  expect(url).toBe('/api/account/recipients/1')
  expect(header(init, TEST_CSRF.headerName)).toBe(TEST_CSRF.token)
})
