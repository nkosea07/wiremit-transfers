import { useEffect, useState } from 'react'
import { api } from '../api'
import { formatLocalTime, formatUsd } from '../format'
import { type Recipient, type Transfer, type TransferStatus, TRANSFER_STATUSES } from '../types'
import { ErrorBanner } from './ErrorBanner'

interface Props {
  customerId: number
  recipients: Recipient[]
  refreshKey: number // bumped by the parent to force a reload
  onChanged: () => void
}

function label(status: TransferStatus): string {
  return status.charAt(0) + status.slice(1).toLowerCase() // PENDING -> Pending
}

export function TransferTable({ customerId, recipients, refreshKey, onChanged }: Props) {
  const [status, setStatus] = useState<TransferStatus | ''>('') // '' = all
  const [transfers, setTransfers] = useState<Transfer[]>([])
  const [loading, setLoading] = useState(false)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [cancellingId, setCancellingId] = useState<number | null>(null)

  useEffect(() => {
    let current = true // ignore answers to requests that a newer one has replaced
    setLoading(true)
    setLoadError(null)
    api
      .listTransfers(customerId, status || undefined)
      .then((list) => current && setTransfers(list))
      .catch((e: Error) => current && setLoadError(`Could not load transfers: ${e.message}`))
      .finally(() => current && setLoading(false))
    return () => {
      current = false
    }
  }, [customerId, status, refreshKey])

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

  const recipientName = (id: number) => recipients.find((r) => r.id === id)?.fullName ?? `#${id}`

  return (
    <section className="card">
      <div className="toolbar">
        <h2>Transfers</h2>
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

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Recipient</th>
              <th className="money">Amount</th>
              <th className="money">Fee</th>
              <th className="money">Total</th>
              <th>Status</th>
              <th>Created</th>
              <th aria-label="Actions" />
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
                      className="secondary-button"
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
                <td colSpan={8} className="muted">
                  No transfers{status ? ` with status ${label(status)}` : ''}.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </section>
  )
}
