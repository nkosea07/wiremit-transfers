import { useEffect, useState } from 'react'
import { api } from './api'
import { CustomerPicker } from './components/CustomerPicker'
import { ErrorBanner } from './components/ErrorBanner'
import { TransferForm } from './components/TransferForm'
import { TransferTable } from './components/TransferTable'
import type { Recipient } from './types'

export default function App() {
  const [customerId, setCustomerId] = useState<number | null>(null)
  const [recipients, setRecipients] = useState<Recipient[]>([])
  const [error, setError] = useState<string | null>(null)
  // Bumped after a create or cancel; the table reloads whenever it changes.
  const [refreshKey, setRefreshKey] = useState(0)
  const refresh = () => setRefreshKey((key) => key + 1)

  // A new customer means new recipients.
  useEffect(() => {
    setRecipients([])
    setError(null)
    if (customerId === null) return

    let current = true // ignore the answer if the user has already picked someone else
    api
      .listRecipients(customerId)
      .then((list) => current && setRecipients(list))
      .catch((e: Error) => current && setError(`Could not load recipients: ${e.message}`))
    return () => {
      current = false
    }
  }, [customerId])

  return (
    <main className="container">
      <header>
        <h1>Wiremit Transfers</h1>
        <p className="muted">Send USD to saved recipients. 3% fee, minimum $2.00.</p>
      </header>

      <CustomerPicker selectedId={customerId} onSelect={setCustomerId} />
      <ErrorBanner message={error} />

      {customerId === null ? (
        <p className="muted">Choose a customer to send money and see their transfers.</p>
      ) : (
        // key: a different customer gets a fresh form and table
        <>
          <TransferForm key={`form-${customerId}`} customerId={customerId} recipients={recipients}
                        onCreated={refresh} />
          <TransferTable key={`table-${customerId}`} customerId={customerId} recipients={recipients}
                         refreshKey={refreshKey} onChanged={refresh} />
        </>
      )}
    </main>
  )
}
