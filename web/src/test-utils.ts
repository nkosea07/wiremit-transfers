import { vi } from 'vitest'
import type { Recipient, Transfer, TransferStatus } from './types'

export const TEST_CSRF = { headerName: 'X-CSRF-TOKEN', token: 'test-csrf-token' }

export function jsonResponse(status: number, body?: unknown): Response {
  if (status === 204) return new Response(null, { status })
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
  })
}

type Handler = (url: string, init: RequestInit) => Response | Promise<Response>

/**
 * Replaces global fetch. GET /api/auth/csrf is answered with a test token, like the real server;
 * every other request goes to {@code handler}.
 */
export function mockApi(handler: Handler) {
  const fetchMock = vi.fn(async (url: string, init: RequestInit = {}) =>
    url === '/api/auth/csrf' ? jsonResponse(200, TEST_CSRF) : handler(url, init))
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

/** The API calls a test made, without the CSRF token fetches. */
export function apiCalls(fetchMock: ReturnType<typeof mockApi>): Array<[string, RequestInit]> {
  return (fetchMock.mock.calls as unknown as Array<[string, RequestInit]>).filter(([url]) => url !== '/api/auth/csrf')
}

export function header(init: RequestInit, name: string): string | undefined {
  return (init.headers as Record<string, string>)[name]
}

export function recipient(id: number, fullName: string, maskedPhone = '•••• 0011'): Recipient {
  return { id, fullName, countryCode: 'ZW', maskedPhone, createdAt: '2026-12-08T09:15:02Z', updatedAt: '2026-12-08T09:15:02Z' }
}

export function transfer(id: number, status: TransferStatus): Transfer {
  return {
    id, customerId: 1, recipientId: 1, amount: 100, fee: 3, total: 103,
    currency: 'USD', status, createdAt: '2026-12-08T09:15:02Z',
  }
}
