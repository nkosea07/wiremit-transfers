// Shapes returned by the Spring API.

export type TransferStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED'

export const TRANSFER_STATUSES: TransferStatus[] = ['PENDING', 'PAID', 'FAILED', 'CANCELLED']

export interface Customer {
  id: number
  fullName: string
}

export interface Recipient {
  id: number
  fullName: string
  countryCode: string
}

export interface Transfer {
  id: number
  customerId: number
  recipientId: number
  amount: number // display only: the server does all money arithmetic
  fee: number
  total: number
  currency: 'USD'
  status: TransferStatus
  createdAt: string // ISO-8601, UTC
}

/** Body of POST /transfers. amount may be a string so the server can reject it with a clear message. */
export interface CreateTransferRequest {
  customerId: number
  recipientId: number | null
  amount: number | string | null
}
