import { type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes, useState } from 'react'

interface CommonProps {
  id: string
  label: string
  error?: string
  hint?: ReactNode
}

/** Screen readers announce the hint and the error together with the field. */
function describedBy(id: string, hint?: ReactNode, error?: string): string | undefined {
  const ids = [hint ? `${id}-hint` : null, error ? `${id}-error` : null].filter(Boolean)
  return ids.length > 0 ? ids.join(' ') : undefined
}

function FieldText({ id, hint, error }: { id: string; hint?: ReactNode; error?: string }) {
  return (
    <>
      {hint && <p id={`${id}-hint`} className="hint">{hint}</p>}
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
    </>
  )
}

export function Field({ id, label, error, hint, ...input }: CommonProps & InputHTMLAttributes<HTMLInputElement>) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <input id={id} aria-invalid={Boolean(error)} aria-describedby={describedBy(id, hint, error)} {...input} />
      <FieldText id={id} hint={hint} error={error} />
    </div>
  )
}

export function SelectField({ id, label, error, hint, children, ...select }:
  CommonProps & SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <select id={id} aria-invalid={Boolean(error)} aria-describedby={describedBy(id, hint, error)} {...select}>
        {children}
      </select>
      <FieldText id={id} hint={hint} error={error} />
    </div>
  )
}

/** A password input with a Show/Hide button, so people can check what they typed. */
export function PasswordField({ id, label, error, hint, ...input }:
  CommonProps & Omit<InputHTMLAttributes<HTMLInputElement>, 'type'>) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="password-input">
        <input id={id} type={visible ? 'text' : 'password'} aria-invalid={Boolean(error)}
               aria-describedby={describedBy(id, hint, error)} {...input} />
        <button type="button" className="button-link" onClick={() => setVisible((v) => !v)}
                aria-controls={id} aria-label={visible ? `Hide ${label.toLowerCase()}` : `Show ${label.toLowerCase()}`}>
          {visible ? 'Hide' : 'Show'}
        </button>
      </div>
      <FieldText id={id} hint={hint} error={error} />
    </div>
  )
}

export function SuccessMessage({ message }: { message: string | null }) {
  if (!message) return null
  return <div className="banner banner-success" role="status">{message}</div>
}
