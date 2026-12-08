import { type FormEvent, useEffect, useRef, useState } from 'react'
import { api, ApiError } from '../api'
import { estimateFee } from '../fee'
import { countryName } from '../countries'
import { formatUsd } from '../format'
import type { Recipient, Transfer } from '../types'
import { ErrorBanner } from './ErrorBanner'
import { Field, SelectField, SuccessMessage } from './Field'

interface Props {
  recipients: Recipient[]
  onCreated: (transfer: Transfer) => void
  onAddRecipient: () => void
}

type FieldErrors = { recipientId?: string; amount?: string }

/** Send the text as a number when it is one; otherwise as-is, so the server explains what's wrong. */
function toAmountValue(text: string): number | string | null {
  const trimmed = text.trim()
  if (trimmed === '') return null
  const value = Number(trimmed)
  return Number.isFinite(value) ? value : trimmed
}

/** crypto.randomUUID needs a secure context (https or localhost); without it, just send no key. */
function newIdempotencyKey(): string | undefined {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto ? crypto.randomUUID() : undefined
}

export function TransferForm({ recipients, onCreated, onAddRecipient }: Props) {
  const [recipientId, setRecipientId] = useState('')
  const [amount, setAmount] = useState('')
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  // One key per submission. It survives a failed attempt that never reached the server, so pressing
  // Send again is a retry of the same request: the server returns the original transfer, never a second one.
  const idempotencyKey = useRef<string | undefined>(undefined)

  function changeForm() {
    idempotencyKey.current = undefined // a different request needs a new key
  }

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

    idempotencyKey.current ??= newIdempotencyKey()
    try {
      const transfer = await api.createTransfer({
        recipientId: recipientId ? Number(recipientId) : null,
        amount: toAmountValue(amount),
      }, idempotencyKey.current)
      idempotencyKey.current = undefined
      setAmount('')
      setSuccess(`Transfer #${transfer.id} recorded as pending: ${formatUsd(transfer.total)} ` +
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
      // No answer from the server (e.g. network down): keep the key, so pressing Send again is a safe retry.
      setBanner(error instanceof Error ? error.message : 'Something went wrong')
      return
    }
    idempotencyKey.current = undefined // the server answered: the next submit is a new request
    if (!error.errors) {
      setBanner(error.detail)
      return
    }
    // Messages for fields on this form go under the field; any others go in the banner.
    const { recipientId: recipientError, amount: amountError, ...others } = error.errors
    setFieldErrors({ recipientId: recipientError, amount: amountError })
    const otherMessages = Object.values(others)
    if (otherMessages.length > 0) setBanner(otherMessages.join(' '))
  }

  const noRecipients = recipients.length === 0

  return (
    <section className="panel" aria-labelledby="new-transfer">
      <h2 id="new-transfer">New transfer</h2>
      <p className="muted">
        Transfers are recorded as pending. No payment provider is connected, so no money moves yet.
      </p>
      {noRecipients ? (
        <div className="empty">
          <p>Save a recipient first, then you can send money to them.</p>
          <button type="button" className="button-secondary" onClick={onAddRecipient}>Go to recipients</button>
        </div>
      ) : (
        // noValidate: the server is the one place the rules live, and its messages are shown below.
        <form onSubmit={handleSubmit} noValidate aria-busy={submitting}>
          <ErrorBanner message={banner} onDismiss={() => setBanner(null)} />
          <SuccessMessage message={success} />
          <SelectField id="recipient" label="Recipient" value={recipientId} error={fieldErrors.recipientId}
                       onChange={(e) => {
                         setRecipientId(e.target.value)
                         changeForm()
                       }}>
            {recipients.map((r) => (
              <option key={r.id} value={r.id}>
                {r.fullName} ({countryName(r.countryCode)}, {r.maskedPhone})
              </option>
            ))}
          </SelectField>
          <Field id="amount" label="Amount (USD)" type="text" inputMode="decimal" placeholder="10.00 – 1000.00"
                 value={amount} error={fieldErrors.amount}
                 onChange={(e) => {
                   setAmount(e.target.value)
                   changeForm()
                   setFieldErrors((errors) => ({ ...errors, amount: undefined }))
                 }} />
          {estimate && (
            <p className="estimate" aria-live="polite">
              Estimated fee {formatUsd(estimate.fee)} · estimated total {formatUsd(estimate.total)}
              <br />
              <small>Estimate only: the amounts saved are the ones the server returns.</small>
            </p>
          )}
          <button type="submit" className="button-primary" disabled={submitting}>
            {submitting ? 'Sending…' : 'Send transfer'}
          </button>
        </form>
      )}
    </section>
  )
}
