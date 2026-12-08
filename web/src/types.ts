// Shapes returned by the Spring API.

export type TransferStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED'

export const TRANSFER_STATUSES: TransferStatus[] = ['PENDING', 'PAID', 'FAILED', 'CANCELLED']

/** The signed-in customer. */
export interface Account {
  id: number
  fullName: string
  email: string
  phone: string | null
  createdAt: string
}

/** A saved recipient. The payout number only ever arrives masked, e.g. "•••• 0011". */
export interface Recipient {
  id: number
  fullName: string
  countryCode: string
  maskedPhone: string
  createdAt: string
  updatedAt: string
}

/** Body for creating or editing a recipient. On edit, an empty phone keeps the saved number. */
export interface RecipientInput {
  fullName: string
  countryCode: string
  phone: string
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

/** Body of POST /account/transfers. amount may be a string so the server can reject it with a clear message. */
export interface CreateTransferRequest {
  recipientId: number | null
  amount: number | string | null
}
