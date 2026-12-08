import { type FormEvent, useState } from 'react'
import { api } from '../api'
import logo from '../assets/wiremit-logo.png'
import { type FormErrors, NO_ERRORS, toFormErrors } from '../forms'
import type { Account } from '../types'
import { ErrorBanner } from './ErrorBanner'
import { Field, PasswordField } from './Field'

interface Props {
  onSignedIn: (account: Account) => void
  notice: string | null // e.g. "Your session has ended", shown above the form
}

type Mode = 'sign-in' | 'register'

export function AuthScreen({ onSignedIn, notice }: Props) {
  const [mode, setMode] = useState<Mode>('sign-in')

  return (
    <main id="main" className="auth">
      <img className="auth-logo" src={logo} alt="Wiremit" width={161} height={40} />
      <section className="panel auth-panel" aria-labelledby="auth-title">
        <h1 id="auth-title">{mode === 'sign-in' ? 'Sign in' : 'Create your account'}</h1>
        {notice && <p className="banner banner-info" role="status">{notice}</p>}
        {mode === 'sign-in' ? <SignInForm onSignedIn={onSignedIn} /> : <RegisterForm onSignedIn={onSignedIn} />}
        <p className="auth-switch">
          {mode === 'sign-in' ? 'New here? ' : 'Already have an account? '}
          <button type="button" className="button-link"
                  onClick={() => setMode(mode === 'sign-in' ? 'register' : 'sign-in')}>
            {mode === 'sign-in' ? 'Create an account' : 'Sign in'}
          </button>
        </p>
      </section>
    </main>
  )
}

function SignInForm({ onSignedIn }: { onSignedIn: (account: Account) => void }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setErrors(NO_ERRORS)
    try {
      onSignedIn(await api.signIn({ email, password }))
    } catch (error) {
      setErrors(toFormErrors(error, ['email', 'password']))
      setPassword('')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate aria-busy={submitting}>
      <ErrorBanner message={errors.banner} />
      <Field id="signin-email" label="Email" type="email" autoComplete="email" required
             value={email} onChange={(e) => setEmail(e.target.value)} error={errors.fields.email} />
      <PasswordField id="signin-password" label="Password" autoComplete="current-password" required
                     value={password} onChange={(e) => setPassword(e.target.value)} error={errors.fields.password} />
      <button type="submit" className="button-primary button-wide" disabled={submitting}>
        {submitting ? 'Signing in…' : 'Sign in'}
      </button>
    </form>
  )
}

function RegisterForm({ onSignedIn }: { onSignedIn: (account: Account) => void }) {
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<FormErrors>(NO_ERRORS)
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setErrors(NO_ERRORS)
    try {
      onSignedIn(await api.register({ fullName, email, phone, password }))
    } catch (error) {
      setErrors(toFormErrors(error, ['fullName', 'email', 'phone', 'password']))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate aria-busy={submitting}>
      <ErrorBanner message={errors.banner} />
      <Field id="register-name" label="Full name" autoComplete="name" required
             value={fullName} onChange={(e) => setFullName(e.target.value)} error={errors.fields.fullName} />
      <Field id="register-email" label="Email" type="email" autoComplete="email" required
             value={email} onChange={(e) => setEmail(e.target.value)} error={errors.fields.email} />
      <Field id="register-phone" label="Mobile number (optional)" type="tel" autoComplete="tel"
             hint="International format, e.g. +263771234567"
             value={phone} onChange={(e) => setPhone(e.target.value)} error={errors.fields.phone} />
      <PasswordField id="register-password" label="Password" autoComplete="new-password" required
                     hint="At least 12 characters. A short phrase is easier to remember."
                     value={password} onChange={(e) => setPassword(e.target.value)} error={errors.fields.password} />
      <button type="submit" className="button-primary button-wide" disabled={submitting}>
        {submitting ? 'Creating account…' : 'Create account'}
      </button>
    </form>
  )
}
