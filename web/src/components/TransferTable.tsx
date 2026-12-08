import { useEffect, useState } from 'react'
import { api } from '../api'
import { formatLocalTime, formatUsd } from '../format'
import { type Recipient, type Transfer, type TransferStatus, TRANSFER_STATUSES } from '../types'
import { ErrorBanner } from './ErrorBanner'

interface Props {
  recipients: Recipient[]
  refreshKey: number // bumped by the parent to force a reload
  onChanged: () => void
}

function label(status: TransferStatus): string {
  return status.charAt(0) + status.slice(1).toLowerCase() // PENDING -> Pending
}

export function TransferTable({ recipients, refreshKey, onChanged }: Props) {
  const [status, setStatus] = useState<TransferStatus | ''>('') // '' = all
  const [transfers, setTransfers] = useState<Transfer[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [cancellingId, setCancellingId] = useState<number | null>(null)

  useEffect(() => {
    let current = true // ignore answers to requests that a newer one has replaced
    setLoading(true)
    setLoadError(null)
    api
      .listTransfers(status || undefined)
      .then((list) => current && setTransfers(list))
      .catch((e: Error) => current && setLoadError(`Could not load transfers: ${e.message}`))
      .finally(() => current && setLoading(false))
    return () => {
      current = false
    }
  }, [status, refreshKey])

  async function cancel(id: number) {
    setCancellingId(id)
    setActionError(null)
    try {
      await api.cancelTransfer(id)
    } catch (e) {
      // 409 (no longer PENDING) or 404: show the server's explanation
      setActionError(e instanceof Error ? e.message : 'Could not cancel the transfer')
    } finally {
      setCancellingId(null)
      onChanged() // reload either way, so the table shows the real current status
    }
  }

  // A recipient the customer has since removed is no longer in the list, but its transfers stay.
  const recipientName = (id: number) => recipients.find((r) => r.id === id)?.fullName ?? 'Removed recipient'

  return (
    <section className="panel" aria-labelledby="transfers-title" aria-busy={loading}>
      <div className="toolbar">
        <h2 id="transfers-title">Your transfers</h2>
        <div>
          <label htmlFor="status-filter">Status</label>
          <select
            id="status-filter"
            value={status}
            onChange={(e) => setStatus(e.target.value as TransferStatus | '')}
          >
            <option value="">All</option>
            {TRANSFER_STATUSES.map((s) => (
              <option key={s} value={s}>
                {label(s)}
              </option>
            ))}
          </select>
        </div>
      </div>

      <ErrorBanner message={loadError} />
      <ErrorBanner message={actionError} onDismiss={() => setActionError(null)} />

      {loading && transfers.length === 0 && <p className="muted" role="status">Loading transfers…</p>}
      <div className="table-wrap">
        <table>
          <caption className="visually-hidden">Your transfers, newest first</caption>
          <thead>
            <tr>
              <th scope="col">ID</th>
              <th scope="col">Recipient</th>
              <th scope="col" className="money">Amount</th>
              <th scope="col" className="money">Fee</th>
              <th scope="col" className="money">Total</th>
              <th scope="col">Status</th>
              <th scope="col">Created</th>
              <th scope="col"><span className="visually-hidden">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            {transfers.map((t) => (
              <tr key={t.id}>
                <td>{t.id}</td>
                <td>{recipientName(t.recipientId)}</td>
                <td className="money">{formatUsd(t.amount)}</td>
                <td className="money">{formatUsd(t.fee)}</td>
                <td className="money">{formatUsd(t.total)}</td>
                <td>
                  <span className={`badge badge-${t.status.toLowerCase()}`}>{label(t.status)}</span>
                </td>
                <td>{formatLocalTime(t.createdAt)}</td>
                <td>
                  {t.status === 'PENDING' && (
                    <button
                      type="button"
                      className="button-secondary button-secondary-danger"
                      aria-label={`Cancel transfer ${t.id}`}
                      onClick={() => cancel(t.id)}
                      disabled={cancellingId === t.id}
                    >
                      {cancellingId === t.id ? 'Cancelling…' : 'Cancel'}
                    </button>
                  )}
                </td>
              </tr>
            ))}
            {!loading && transfers.length === 0 && (
              <tr>
                <td colSpan={8} className="empty">
                  {status ? `No ${label(status).toLowerCase()} transfers.` : 'No transfers yet.'}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  )
}
