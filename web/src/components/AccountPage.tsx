import { type FormEvent, useState } from 'react'
import { api } from '../api'
import { type FormErrors, NO_ERRORS, toFormErrors } from '../forms'
import type { Account } from '../types'
import { ErrorBanner } from './ErrorBanner'
import { Field, PasswordField, SuccessMessage } from './Field'

interface Props {
  account: Account
  onAccountChanged: (account: Account) => void
}

export function AccountPage({ account, onAccountChanged }: Props) {
  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Account</h1>
      </div>
      <DetailsForm account={account} onAccountChanged={onAccountChanged} />
      <EmailForm account={account} onAccountChanged={onAccountChanged} />
      <PasswordForm />
    </>
  )
}

function DetailsForm({ account, onAccountChanged }: Props) {
  const [fullName, setFullName] = useState(account.fullName)
  const [phone, setPhone] = useState(account.phone ?? '')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setErrors(NO_ERRORS)
    setSuccess(null)
    try {
      const updated = await api.updateDetails({ fullName, phone })
      setFullName(updated.fullName)
      setPhone(updated.phone ?? '')
      onAccountChanged(updated)
      setSuccess('Your details were saved.')
    } catch (error) {
      setErrors(toFormErrors(error, ['fullName', 'phone']))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form className="panel" onSubmit={handleSubmit} noValidate aria-busy={submitting} aria-labelledby="details-title">
      <h2 id="details-title">Your details</h2>
      <ErrorBanner message={errors.banner} />
      <SuccessMessage message={success} />
      <Field id="account-name" label="Full name" autoComplete="name" required
             value={fullName} onChange={(e) => setFullName(e.target.value)} error={errors.fields.fullName} />
      <Field id="account-phone" label="Mobile number (optional)" type="tel" autoComplete="tel"
             hint="International format, e.g. +263771234567"
             value={phone} onChange={(e) => setPhone(e.target.value)} error={errors.fields.phone} />
      <button type="submit" className="button-primary" disabled={submitting}>
        {submitting ? 'Saving…' : 'Save details'}
      </button>
    </form>
  )
}

function EmailForm({ account, onAccountChanged }: Props) {
  const [email, setEmail] = useState(account.email)
  const [currentPassword, setCurrentPassword] = useState('')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setErrors(NO_ERRORS)
    setSuccess(null)
    try {
      const updated = await api.changeEmail({ email, currentPassword })
      onAccountChanged(updated)
      setSuccess(`You now sign in with ${updated.email}.`)
    } catch (error) {
      setErrors(toFormErrors(error, ['email', 'currentPassword']))
    } finally {
      setCurrentPassword('')
      setSubmitting(false)
    }
  }

  return (
    <form className="panel" onSubmit={handleSubmit} noValidate aria-busy={submitting} aria-labelledby="email-title">
      <h2 id="email-title">Sign-in email</h2>
      <ErrorBanner message={errors.banner} />
      <SuccessMessage message={success} />
      <Field id="account-email" label="Email" type="email" autoComplete="email" required
             value={email} onChange={(e) => setEmail(e.target.value)} error={errors.fields.email} />
      <PasswordField id="email-current-password" label="Current password" autoComplete="current-password" required
                     hint="Needed to change how you sign in."
                     value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)}
                     error={errors.fields.currentPassword} />
      <button type="submit" className="button-primary" disabled={submitting}>
        {submitting ? 'Saving…' : 'Change email'}
      </button>
    </form>
  )
}

function PasswordForm() {
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [success, setSuccess] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setErrors(NO_ERRORS)
    setSuccess(null)
    if (newPassword !== confirmPassword) {
      setErrors({ fields: { confirmPassword: 'The two new passwords are different' }, banner: null })
      return
    }
    setSubmitting(true)
    try {
      await api.changePassword({ currentPassword, newPassword })
      setNewPassword('')
      setConfirmPassword('')
      setSuccess('Password changed. You have been signed out everywhere else.')
    } catch (error) {
      setErrors(toFormErrors(error, ['currentPassword', 'newPassword']))
    } finally {
      setCurrentPassword('')
      setSubmitting(false)
    }
  }

  return (
    <form className="panel" onSubmit={handleSubmit} noValidate aria-busy={submitting} aria-labelledby="password-title">
      <h2 id="password-title">Password</h2>
      <ErrorBanner message={errors.banner} />
      <SuccessMessage message={success} />
      <PasswordField id="password-current" label="Current password" autoComplete="current-password" required
                     value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)}
                     error={errors.fields.currentPassword} />
      <PasswordField id="password-new" label="New password" autoComplete="new-password" required
                     hint="At least 12 characters."
                     value={newPassword} onChange={(e) => setNewPassword(e.target.value)}
                     error={errors.fields.newPassword} />
      <PasswordField id="password-confirm" label="Confirm new password" autoComplete="new-password" required
                     value={confirmPassword} onChange={(e) => setConfirmPassword(e.target.value)}
                     error={errors.fields.confirmPassword} />
      <button type="submit" className="button-primary" disabled={submitting}>
        {submitting ? 'Changing…' : 'Change password'}
      </button>
    </form>
  )
}
