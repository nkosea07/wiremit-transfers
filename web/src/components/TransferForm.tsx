import { type FormEvent, useEffect, useState } from 'react'
import { api, ApiError } from '../api'
import { estimateFee } from '../fee'
import { formatUsd } from '../format'
import type { Recipient, Transfer } from '../types'
import { ErrorBanner } from './ErrorBanner'

interface Props {
  customerId: number
  recipients: Recipient[]
  onCreated: (transfer: Transfer) => void
}

type FieldErrors = { recipientId?: string; amount?: string }

/** Send the text as a number when it is one; otherwise as-is, so the server explains what's wrong. */
function toAmountValue(text: string): number | string | null {
  const trimmed = text.trim()
  if (trimmed === '') return null
  const value = Number(trimmed)
  return Number.isFinite(value) ? value : trimmed
}

export function TransferForm({ customerId, recipients, onCreated }: Props) {
  const [recipientId, setRecipientId] = useState('')
  const [amount, setAmount] = useState('')
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  // Default to the first recipient once the list arrives.
  useEffect(() => {
    if (!recipients.some((r) => String(r.id) === recipientId)) {
      setRecipientId(recipients.length > 0 ? String(recipients[0].id) : '')
    }
  }, [recipients, recipientId])

  const estimate = estimateFee(Number(amount))

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setFieldErrors({})
    setBanner(null)
    setSuccess(null)

    try {
      const transfer = await api.createTransfer({
        customerId,
        recipientId: recipientId ? Number(recipientId) : null,
        amount: toAmountValue(amount),
      })
      setAmount('')
      setSuccess(`Transfer #${transfer.id} created: ${formatUsd(transfer.total)} charged, ` +
        `including a ${formatUsd(transfer.fee)} fee.`)
      onCreated(transfer)
    } catch (error) {
      showError(error)
    } finally {
      setSubmitting(false)
    }
  }

  function showError(error: unknown) {
    if (!(error instanceof ApiError)) {
      setBanner(error instanceof Error ? error.message : 'Something went wrong')
      return
    }
    if (!error.errors) {
      setBanner(error.detail)
      return
    }
    // Messages for fields on this form go under the field; any others (e.g. customerId) go in the banner.
    const { recipientId: recipientError, amount: amountError, ...others } = error.errors
    setFieldErrors({ recipientId: recipientError, amount: amountError })
    const otherMessages = Object.values(others)
    if (otherMessages.length > 0) setBanner(otherMessages.join(' '))
  }

  const noRecipients = recipients.length === 0

  return (
    <section className="card">
      <h2>New transfer</h2>
      {/* noValidate: the server is the one place the rules live, and its messages are shown below. */}
      <form onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label htmlFor="recipient">Recipient</label>
          <select
            id="recipient"
            value={recipientId}
            onChange={(e) => setRecipientId(e.target.value)}
            disabled={noRecipients}
            aria-invalid={Boolean(fieldErrors.recipientId)}
            aria-describedby={fieldErrors.recipientId ? 'recipient-error' : undefined}
          >
            {recipients.map((r) => (
              <option key={r.id} value={r.id}>
                {r.fullName} ({r.countryCode})
              </option>
            ))}
          </select>
          {noRecipients && <p className="muted">This customer has no saved recipients.</p>}
          {fieldErrors.recipientId && (
            <p id="recipient-error" className="field-error">{fieldErrors.recipientId}</p>
          )}
        </div>

        <div className="field">
          <label htmlFor="amount">Amount (USD)</label>
          <input
            id="amount"
            type="text"
            inputMode="decimal"
            placeholder="10.00 – 1000.00"
            value={amount}
            onChange={(e) => {
              setAmount(e.target.value)
              setFieldErrors((errors) => ({ ...errors, amount: undefined }))
            }}
            aria-invalid={Boolean(fieldErrors.amount)}
            aria-describedby={fieldErrors.amount ? 'amount-error' : undefined}
          />
          {fieldErrors.amount && <p id="amount-error" className="field-error">{fieldErrors.amount}</p>}
        </div>

        {estimate && (
          <p className="estimate">
            Estimated fee {formatUsd(estimate.fee)} · estimated total {formatUsd(estimate.total)}
            <br />
            <small>Estimate only: the amounts saved are the ones the server returns.</small>
          </p>
        )}

        <button type="submit" className="primary-button" disabled={submitting || noRecipients}>
          {submitting ? 'Sending…' : 'Send transfer'}
        </button>
      </form>

      <ErrorBanner message={banner} onDismiss={() => setBanner(null)} />
      {success && (
        <div className="banner banner-success" role="status">
          {success}
        </div>
      )}
    </section>
  )
}
