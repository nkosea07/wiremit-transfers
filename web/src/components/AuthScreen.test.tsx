import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { resetCsrfToken } from '../api'
import { apiCalls, header, jsonResponse, mockApi, TEST_CSRF } from '../test-utils'
import { AuthScreen } from './AuthScreen'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  resetCsrfToken()
})

it('signs in with the CSRF token and passes the account up', async () => {
  const account = { id: 5, fullName: 'Alice Banda', email: 'alice@example.com', phone: null, createdAt: '2026-12-08T09:00:00Z' }
  const fetchMock = mockApi(() => jsonResponse(200, account))
  const onSignedIn = vi.fn()
  render(<AuthScreen onSignedIn={onSignedIn} notice={null} />)

  fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'alice@example.com' } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'correct-horse-battery' } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))

  await vi.waitFor(() => expect(onSignedIn).toHaveBeenCalledWith(account))
  const [[url, init]] = apiCalls(fetchMock)
  expect(url).toBe('/api/auth/login')
  expect(header(init, TEST_CSRF.headerName)).toBe(TEST_CSRF.token)
})

it('shows the server’s message when sign-in fails, and clears the password', async () => {
  mockApi(() => jsonResponse(401, { detail: 'Email or password is incorrect' }))
  render(<AuthScreen onSignedIn={vi.fn()} notice={null} />)

  fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'alice@example.com' } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'wrong-password' } })
  fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))

  expect((await screen.findByRole('alert')).textContent).toBe('Email or password is incorrect')
  expect((screen.getByLabelText('Password') as HTMLInputElement).value).toBe('')
})

it('shows registration errors under the matching fields', async () => {
  mockApi(() => jsonResponse(400, {
    detail: 'One or more fields are invalid',
    errors: { email: 'Enter a valid email address', password: 'Use 12 to 128 characters' },
  }))
  render(<AuthScreen onSignedIn={vi.fn()} notice={null} />)

  fireEvent.click(screen.getByRole('button', { name: 'Create an account' }))
  fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Alice Banda' } })
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'alice' } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'short' } })
  fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

  expect(await screen.findByText('Enter a valid email address')).toBeDefined()
  expect(screen.getByText('Use 12 to 128 characters')).toBeDefined()
  expect(screen.getByLabelText('Email').getAttribute('aria-invalid')).toBe('true')
})

it('lets people see the password they typed', () => {
  mockApi(() => jsonResponse(200, {}))
  render(<AuthScreen onSignedIn={vi.fn()} notice={null} />)
  const password = screen.getByLabelText('Password') as HTMLInputElement

  expect(password.type).toBe('password')
  fireEvent.click(screen.getByRole('button', { name: 'Show password' }))
  expect(password.type).toBe('text')
})
