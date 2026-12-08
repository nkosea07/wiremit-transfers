import { type FormEvent, useState } from 'react'
import { api } from '../api'
import { countryName, RECIPIENT_COUNTRIES } from '../countries'
import { type FormErrors, NO_ERRORS, toFormErrors } from '../forms'
import type { Recipient } from '../types'
import { ErrorBanner } from './ErrorBanner'
import { Field, SelectField } from './Field'

interface Props {
  recipient?: Recipient // present when editing
  onSaved: (recipient: Recipient) => void
  onCancel: () => void
}

/**
 * Only what a payout needs: name, country, mobile number. When editing, the saved number is never shown
 * (the server only sends its last 4 digits); leave the field empty to keep it.
 */
export function RecipientForm({ recipient, onSaved, onCancel }: Props) {
  const editing = recipient !== undefined
  const [fullName, setFullName] = useState(recipient?.fullName ?? '')
  const [countryCode, setCountryCode] = useState(recipient?.countryCode ?? RECIPIENT_COUNTRIES[0])
  const [phone, setPhone] = useState('')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setErrors(NO_ERRORS)
    try {
      const body = { fullName, countryCode, phone }
      onSaved(editing ? await api.updateRecipient(recipient.id, body) : await api.createRecipient(body))
    } catch (error) {
      setErrors(toFormErrors(error, ['fullName', 'countryCode', 'phone']))
    } finally {
      setSubmitting(false)
    }
  }

  const countries = RECIPIENT_COUNTRIES.includes(countryCode) ? RECIPIENT_COUNTRIES : [countryCode, ...RECIPIENT_COUNTRIES]
  const title = editing ? `Edit ${recipient.fullName}` : 'Add a recipient'

  return (
    <form className="panel" onSubmit={handleSubmit} noValidate aria-busy={submitting} aria-label={title}>
      <h2>{title}</h2>
      <ErrorBanner message={errors.banner} />
      <Field id="recipient-name" label="Full name" autoComplete="off" required autoFocus
             value={fullName} onChange={(e) => setFullName(e.target.value)} error={errors.fields.fullName} />
      <SelectField id="recipient-country" label="Country" value={countryCode}
                   onChange={(e) => setCountryCode(e.target.value)} error={errors.fields.countryCode}>
        {countries.map((code) => (
          <option key={code} value={code}>{countryName(code)}</option>
        ))}
      </SelectField>
      <Field id="recipient-phone" label={editing ? 'New mobile number (optional)' : 'Mobile number'}
             type="tel" autoComplete="off" required={!editing}
             hint={editing
               ? `The saved number ends in ${recipient.maskedPhone.replace(/[^0-9]/g, '')}. Leave this empty to keep it.`
               : 'The mobile wallet number the money is paid to, in international format, e.g. +263771234567'}
             value={phone} onChange={(e) => setPhone(e.target.value)} error={errors.fields.phone} />
      <div className="actions">
        <button type="submit" className="button-primary" disabled={submitting}>
          {submitting ? 'Saving…' : editing ? 'Save changes' : 'Save recipient'}
        </button>
        <button type="button" className="button-secondary" onClick={onCancel} disabled={submitting}>Cancel</button>
      </div>
    </form>
  )
}
