import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import App from './App'
import { resetCsrfToken } from './api'
import { jsonResponse, mockApi, recipient } from './test-utils'

const account = { id: 5, fullName: 'Alice Banda', email: 'alice@example.com', phone: null, createdAt: '2026-12-08T09:00:00Z' }

beforeEach(() => {
  window.location.hash = ''
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  resetCsrfToken()
})

it('shows the sign-in screen when there is no session', async () => {
  mockApi(() => jsonResponse(401, { detail: 'Sign in to continue' }))
  render(<App />)

  expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeDefined()
  expect(screen.queryByRole('status', { name: /session has ended/ })).toBeNull() // no alarm on a first visit
})

it('opens on the recipients page for a signed-in customer', async () => {
  mockApi((url) => url === '/api/account'
    ? jsonResponse(200, account)
    : jsonResponse(200, [recipient(1, 'Nyasha Moyo')]))
  render(<App />)

  expect(await screen.findByRole('heading', { name: 'Recipients', level: 1 })).toBeDefined()
  expect(screen.getByRole('link', { name: 'Recipients' }).getAttribute('aria-current')).toBe('page')
  expect(await screen.findByText('Nyasha Moyo')).toBeDefined()
})

it('returns to sign-in with an explanation when the server ends the session', async () => {
  let sessionValid = true
  mockApi((url) => {
    if (url === '/api/account') return jsonResponse(200, account)
    return sessionValid ? jsonResponse(200, []) : jsonResponse(401, { detail: 'Sign in to continue' })
  })
  render(<App />)
  await screen.findByRole('heading', { name: 'Recipients', level: 1 })

  sessionValid = false // e.g. the password was changed on another device
  window.location.hash = 'transfers'
  fireEvent(window, new HashChangeEvent('hashchange'))

  expect(await screen.findByText('Your session has ended. Sign in again to continue.')).toBeDefined()
  expect(screen.getByRole('heading', { name: 'Sign in' })).toBeDefined()
})

it('signs out', async () => {
  mockApi((url, init) => {
    if (url === '/api/auth/logout' && init.method === 'POST') return jsonResponse(204)
    return url === '/api/account' ? jsonResponse(200, account) : jsonResponse(200, [])
  })
  render(<App />)

  fireEvent.click(await screen.findByRole('button', { name: 'Sign out' }))

  expect(await screen.findByText('You have signed out.')).toBeDefined()
})
