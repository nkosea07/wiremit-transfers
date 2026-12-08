import { useEffect, useState } from 'react'
import { api } from '../api'
import type { Customer } from '../types'
import { ErrorBanner } from './ErrorBanner'

interface Props {
  selectedId: number | null
  onSelect: (customerId: number | null) => void
}

export function CustomerPicker({ selectedId, onSelect }: Props) {
  const [customers, setCustomers] = useState<Customer[]>([])
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api
      .listCustomers()
      .then(setCustomers)
      .catch((e: Error) => setError(`Could not load customers: ${e.message}`))
  }, [])

  return (
    <section className="card">
      <label htmlFor="customer">Customer</label>
      <select
        id="customer"
        value={selectedId ?? ''}
        onChange={(e) => onSelect(e.target.value ? Number(e.target.value) : null)}
      >
        <option value="">Choose a customer…</option>
        {customers.map((c) => (
          <option key={c.id} value={c.id}>
            {c.fullName}
          </option>
        ))}
      </select>
      <ErrorBanner message={error} />
    </section>
  )
}
