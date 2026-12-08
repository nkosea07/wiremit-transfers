import { useEffect, useState } from 'react'
import { api } from '../api'
import { countryName } from '../countries'
import type { Recipient } from '../types'
import { ErrorBanner } from './ErrorBanner'
import { SuccessMessage } from './Field'
import { MaskedNumber } from './MaskedNumber'
import { RecipientForm } from './RecipientForm'

type Editing = { mode: 'none' } | { mode: 'add' } | { mode: 'edit'; recipient: Recipient }

export function RecipientsPage() {
  const [recipients, setRecipients] = useState<Recipient[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [editing, setEditing] = useState<Editing>({ mode: 'none' })
  const [confirmingDelete, setConfirmingDelete] = useState<number | null>(null)
  const [deleting, setDeleting] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)

  async function load() {
    setLoading(true)
    setLoadError(null)
    try {
      setRecipients(await api.listRecipients())
    } catch (e) {
      setLoadError(`Could not load your recipients. ${e instanceof Error ? e.message : ''}`)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    load()
  }, [])

  function saved(recipient: Recipient) {
    setSuccess(editing.mode === 'add' ? `${recipient.fullName} was added.` : `${recipient.fullName} was updated.`)
    setEditing({ mode: 'none' })
    load()
  }

  async function remove(recipient: Recipient) {
    setDeleting(true)
    setActionError(null)
    try {
      await api.deleteRecipient(recipient.id)
      setSuccess(`${recipient.fullName} was removed.`)
      setConfirmingDelete(null)
      load()
    } catch (e) {
      setActionError(e instanceof Error ? e.message : 'Could not remove the recipient')
    } finally {
      setDeleting(false)
    }
  }

  function startEditing(next: Editing) {
    setSuccess(null)
    setActionError(null)
    setConfirmingDelete(null)
    setEditing(next)
  }

  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Recipients</h1>
        {editing.mode === 'none' && (
          <button type="button" className="button-primary" onClick={() => startEditing({ mode: 'add' })}>
            Add recipient
          </button>
        )}
      </div>

      <SuccessMessage message={success} />
      <ErrorBanner message={actionError} onDismiss={() => setActionError(null)} />

      {editing.mode !== 'none' && (
        <RecipientForm
          key={editing.mode === 'edit' ? editing.recipient.id : 'new'}
          recipient={editing.mode === 'edit' ? editing.recipient : undefined}
          onSaved={saved}
          onCancel={() => setEditing({ mode: 'none' })}
        />
      )}

      <section className="panel" aria-labelledby="saved-recipients" aria-busy={loading}>
        <h2 id="saved-recipients">Saved recipients</h2>
        {loading && <p className="muted" role="status">Loading recipients…</p>}
        {loadError && (
          <div className="banner banner-error" role="alert">
            <span>{loadError}</span>
            <button type="button" className="button-link" onClick={load}>Try again</button>
          </div>
        )}
        {!loading && !loadError && recipients.length === 0 && (
          <p className="empty">You have no saved recipients yet. Add the people you send money to.</p>
        )}
        {recipients.length > 0 && (
          <ul className="recipient-list">
            {recipients.map((r) => (
              <li key={r.id} className="recipient">
                <div className="recipient-details">
                  <span className="recipient-name">{r.fullName}</span>
                  <span className="muted">
                    {countryName(r.countryCode)} · <MaskedNumber masked={r.maskedPhone} />
                  </span>
                </div>
                {confirmingDelete === r.id ? (
                  <div className="confirm" role="group" aria-label={`Remove ${r.fullName}?`}>
                    <span>Remove {r.fullName}? Past transfers stay in your history.</span>
                    <div className="actions">
                      <button type="button" className="button-danger" onClick={() => remove(r)} disabled={deleting}>
                        {deleting ? 'Removing…' : 'Remove'}
                      </button>
                      <button type="button" className="button-secondary" onClick={() => setConfirmingDelete(null)}
                              disabled={deleting}>Keep</button>
                    </div>
                  </div>
                ) : (
                  <div className="actions">
                    <button type="button" className="button-secondary"
                            onClick={() => startEditing({ mode: 'edit', recipient: r })}
                            aria-label={`Edit ${r.fullName}`}>Edit</button>
                    <button type="button" className="button-secondary button-secondary-danger"
                            onClick={() => { setSuccess(null); setConfirmingDelete(r.id) }}
                            aria-label={`Remove ${r.fullName}`}>Remove</button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>
    </>
  )
}
