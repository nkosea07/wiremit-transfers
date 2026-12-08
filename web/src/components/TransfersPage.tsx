import { useEffect, useState } from 'react'
import { api } from '../api'
import type { Recipient } from '../types'
import { ErrorBanner } from './ErrorBanner'
import { TransferForm } from './TransferForm'
import { TransferTable } from './TransferTable'

export function TransfersPage({ onAddRecipient }: { onAddRecipient: () => void }) {
  const [recipients, setRecipients] = useState<Recipient[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Bumped after a create or cancel; the table reloads whenever it changes.
  const [refreshKey, setRefreshKey] = useState(0)
  const refresh = () => setRefreshKey((key) => key + 1)

  useEffect(() => {
    api.listRecipients()
      .then(setRecipients)
      .catch((e: Error) => setError(`Could not load your recipients. ${e.message}`))
  }, [])

  return (
    <>
      <div className="page-heading">
        <h1 tabIndex={-1}>Send money</h1>
      </div>
      <ErrorBanner message={error} />
      {recipients === null && !error && <p className="muted" role="status">Loading…</p>}
      {recipients !== null && (
        <>
          <TransferForm recipients={recipients} onCreated={refresh} onAddRecipient={onAddRecipient} />
          <TransferTable recipients={recipients} refreshKey={refreshKey} onChanged={refresh} />
        </>
      )}
    </>
  )
}
