import type {
  Account,
  CreateTransferRequest,
  Recipient,
  RecipientInput,
  Transfer,
  TransferStatus,
} from './types'

/** An error response from the API, carrying the fields of its RFC 7807 ProblemDetail. */
export class ApiError extends Error {
  readonly status: number
  readonly detail: string
  readonly errors?: Record<string, string>

  constructor(status: number, detail: string, errors?: Record<string, string>) {
    super(detail)
    this.status = status
    this.detail = detail
    this.errors = errors
  }
}

interface ProblemDetail {
  detail?: string
  errors?: Record<string, string>
}

// ---- CSRF ------------------------------------------------------------------------------------------
// The server keeps a CSRF token in the session and wants it back in a header on every request that
// changes something. We fetch it when first needed, and again after the server rotates it (sign-in,
// sign-out, password or email change) or rejects it (403).

let csrf: { headerName: string; token: string } | null = null

async function csrfHeader(): Promise<Record<string, string>> {
  if (!csrf) {
    const response = await fetch('/api/auth/csrf', { headers: { Accept: 'application/json' } })
    if (!response.ok) throw new ApiError(response.status, 'Could not reach the server. Try again.')
    csrf = await response.json()
  }
  return { [csrf!.headerName]: csrf!.token }
}

/** Forget the token; the next request that changes something fetches a fresh one. */
export function resetCsrfToken() {
  csrf = null
}

// ---- Signed-out notification --------------------------------------------------------------------------

let onSessionEnded: () => void = () => {}

/** Called when the server answers 401: the session expired or was ended elsewhere. */
export function setSessionEndedHandler(handler: () => void) {
  onSessionEnded = handler
}

// ---- request ---------------------------------------------------------------------------------------

const SAFE_METHODS = ['GET', 'HEAD']

/**
 * fetch with base path /api. Resolves with the JSON body (undefined for 204), or throws ApiError on a
 * non-2xx status. The session cookie is HttpOnly: the browser sends it; this code never sees it.
 */
export async function request<T>(path: string, init: RequestInit = {}, retried = false): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase()
  const headers: Record<string, string> = {
    Accept: 'application/json',
    'Content-Type': 'application/json',
    ...(init.headers as Record<string, string>),
    ...(SAFE_METHODS.includes(method) ? {} : await csrfHeader()),
  }
  const response = await fetch(`/api${path}`, { ...init, method, headers, credentials: 'same-origin' })

  if (response.status === 403 && !retried && !SAFE_METHODS.includes(method)) {
    resetCsrfToken() // the token was rotated or expired: fetch a new one and try once more
    return request<T>(path, init, true)
  }
  if (!response.ok) {
    let problem: ProblemDetail = {}
    try {
      problem = await response.json()
    } catch {
      // not JSON (e.g. a proxy error page): fall back to the status code below
    }
    if (response.status === 401 && !path.startsWith('/auth/')) {
      onSessionEnded()
    }
    throw new ApiError(
      response.status,
      problem.detail ?? `Request failed with status ${response.status}`,
      problem.errors,
    )
  }
  if (response.status === 204) {
    return undefined as T
  }
  return response.json() as Promise<T>
}

const json = (method: string, body: unknown): RequestInit => ({ method, body: JSON.stringify(body) })

export const api = {
  // ---- session ----
  getAccount: () => request<Account>('/account'),

  register: async (body: { fullName: string; email: string; phone: string; password: string }) => {
    const account = await request<Account>('/auth/register', json('POST', body))
    resetCsrfToken() // the server issued a new token with the new session
    return account
  },

  signIn: async (body: { email: string; password: string }) => {
    const account = await request<Account>('/auth/login', json('POST', body))
    resetCsrfToken()
    return account
  },

  signOut: async () => {
    await request<void>('/auth/logout', { method: 'POST' })
    resetCsrfToken()
  },

  // ---- account ----
  updateDetails: (body: { fullName: string; phone: string }) => request<Account>('/account', json('PUT', body)),

  changeEmail: async (body: { email: string; currentPassword: string }) => {
    const account = await request<Account>('/account/email', json('PUT', body))
    resetCsrfToken()
    return account
  },

  changePassword: async (body: { currentPassword: string; newPassword: string }) => {
    await request<void>('/account/password', json('PUT', body))
    resetCsrfToken()
  },

  // ---- recipients ----
  listRecipients: () => request<Recipient[]>('/account/recipients'),

  createRecipient: (body: RecipientInput) => request<Recipient>('/account/recipients', json('POST', body)),

  updateRecipient: (id: number, body: RecipientInput) =>
    request<Recipient>(`/account/recipients/${id}`, json('PUT', body)),

  deleteRecipient: (id: number) => request<void>(`/account/recipients/${id}`, { method: 'DELETE' }),

  // ---- transfers ----
  listTransfers: (status?: TransferStatus) =>
    request<Transfer[]>(`/account/transfers${status ? `?status=${status}` : ''}`),

  // With an idempotency key, sending the same request again returns the original transfer instead of a new one.
  createTransfer: (body: CreateTransferRequest, idempotencyKey?: string) =>
    request<Transfer>('/account/transfers', {
      ...json('POST', body),
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    }),

  cancelTransfer: (id: number) => request<Transfer>(`/account/transfers/${id}/cancel`, { method: 'PATCH' }),
}
