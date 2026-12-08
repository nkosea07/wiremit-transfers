import type { CreateTransferRequest, Customer, Recipient, Transfer, TransferStatus } from './types'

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

/** fetch with base path /api. Resolves with the JSON body, or throws ApiError on a non-2xx status. */
export async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(`/api${path}`, {
    ...init,
    headers: { Accept: 'application/json', 'Content-Type': 'application/json', ...init.headers },
  })

  if (!response.ok) {
    let problem: ProblemDetail = {}
    try {
      problem = await response.json()
    } catch {
      // not JSON (e.g. a proxy error page): fall back to the status code below
    }
    throw new ApiError(
      response.status,
      problem.detail ?? `Request failed with status ${response.status}`,
      problem.errors,
    )
  }
  return response.json() as Promise<T>
}

export const api = {
  listCustomers: () => request<Customer[]>('/customers'),

  listRecipients: (customerId: number) => request<Recipient[]>(`/customers/${customerId}/recipients`),

  listTransfers: (customerId: number, status?: TransferStatus) =>
    request<Transfer[]>(`/customers/${customerId}/transfers${status ? `?status=${status}` : ''}`),

  // With an idempotency key, sending the same request again returns the original transfer instead of a new one.
  createTransfer: (body: CreateTransferRequest, idempotencyKey?: string) =>
    request<Transfer>('/transfers', {
      method: 'POST',
      body: JSON.stringify(body),
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {},
    }),

  cancelTransfer: (id: number) => request<Transfer>(`/transfers/${id}/cancel`, { method: 'PATCH' }),
}
