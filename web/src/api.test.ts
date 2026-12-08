import { afterEach, expect, it, vi } from 'vitest'
import { api, resetCsrfToken } from './api'
import { apiCalls, header, jsonResponse, mockApi, recipient } from './test-utils'

afterEach(() => {
  vi.unstubAllGlobals()
  resetCsrfToken()
})

it('fetches a new CSRF token and retries once when the server rejects the old one', async () => {
  let tokenRequests = 0
  let attempts = 0
  const fetchMock = vi.fn(async (url: string, _init: RequestInit = {}) => {
    if (url === '/api/auth/csrf') {
      tokenRequests += 1
      return jsonResponse(200, { headerName: 'X-CSRF-TOKEN', token: `token-${tokenRequests}` })
    }
    attempts += 1
    return attempts === 1 ? jsonResponse(403, { detail: 'stale token' }) : jsonResponse(204)
  })
  vi.stubGlobal('fetch', fetchMock)

  await api.deleteRecipient(1)

  const deletes = (fetchMock.mock.calls as unknown as Array<[string, RequestInit]>).filter(([url]) => url !== '/api/auth/csrf')
  expect(deletes.map(([, init]) => header(init, 'X-CSRF-TOKEN'))).toEqual(['token-1', 'token-2'])
})

it('does not send a CSRF token on reads', async () => {
  const fetchMock = mockApi(() => jsonResponse(200, [recipient(1, 'Nyasha Moyo')]))

  await api.listRecipients()

  expect(fetchMock.mock.calls.some(([url]) => url === '/api/auth/csrf')).toBe(false)
  expect(header(apiCalls(fetchMock)[0][1], 'X-CSRF-TOKEN')).toBeUndefined()
})
