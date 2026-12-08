import { useEffect, useRef, useState } from 'react'
import { api, ApiError, setSessionEndedHandler } from './api'
import logo from './assets/wiremit-logo.png'
import { AccountPage } from './components/AccountPage'
import { AuthScreen } from './components/AuthScreen'
import { ErrorBanner } from './components/ErrorBanner'
import { RecipientsPage } from './components/RecipientsPage'
import { TransfersPage } from './components/TransfersPage'
import type { Account } from './types'

// One page, no router: the current view lives in the URL hash (#recipients), so links, Back and refresh work.
const VIEWS = { recipients: 'Recipients', transfers: 'Send money', account: 'Account' } as const
type View = keyof typeof VIEWS

function viewFromHash(): View {
  const hash = window.location.hash.slice(1)
  return hash in VIEWS ? (hash as View) : 'recipients'
}

type Session =
  | { state: 'checking' }
  | { state: 'unreachable' }
  | { state: 'signed-out'; notice: string | null }
  | { state: 'signed-in'; account: Account }

export default function App() {
  const [session, setSession] = useState<Session>({ state: 'checking' })
  const [view, setView] = useState<View>(viewFromHash)
  const [signOutError, setSignOutError] = useState<string | null>(null)
  const [signingOut, setSigningOut] = useState(false)
  const signedIn = useRef(false)
  const mainRef = useRef<HTMLElement>(null)

  signedIn.current = session.state === 'signed-in'

  async function checkSession() {
    setSession({ state: 'checking' })
    try {
      setSession({ state: 'signed-in', account: await api.getAccount() })
    } catch (error) {
      const notSignedIn = error instanceof ApiError && error.status === 401
      setSession(notSignedIn ? { state: 'signed-out', notice: null } : { state: 'unreachable' })
    }
  }

  useEffect(() => {
    // The server ended the session (idle or absolute timeout, password changed elsewhere, signed out elsewhere).
    setSessionEndedHandler(() => {
      if (signedIn.current) {
        setSession({ state: 'signed-out', notice: 'Your session has ended. Sign in again to continue.' })
      }
    })
    checkSession()
    const onHashChange = () => setView(viewFromHash())
    window.addEventListener('hashchange', onHashChange)
    return () => window.removeEventListener('hashchange', onHashChange)
  }, [])

  // After moving to another view, put keyboard and screen-reader focus on its heading.
  const firstRender = useRef(true)
  useEffect(() => {
    if (firstRender.current) {
      firstRender.current = false
      return
    }
    mainRef.current?.querySelector<HTMLElement>('h1')?.focus()
  }, [view])

  async function signOut() {
    setSigningOut(true)
    setSignOutError(null)
    try {
      await api.signOut()
      setSession({ state: 'signed-out', notice: 'You have signed out.' })
    } catch {
      setSignOutError('Could not sign out. Check your connection and try again.')
    } finally {
      setSigningOut(false)
    }
  }

  if (session.state === 'checking') {
    return <p className="page-status" role="status">Loading…</p>
  }

  if (session.state === 'unreachable') {
    return (
      <main id="main" className="auth">
        <div className="banner banner-error" role="alert">
          <span>The service can't be reached right now.</span>
          <button type="button" className="button-link" onClick={checkSession}>Try again</button>
        </div>
      </main>
    )
  }

  if (session.state === 'signed-out') {
    return (
      <>
        <AuthScreen
          notice={session.notice}
          onSignedIn={(account) => setSession({ state: 'signed-in', account })}
        />
        <Footer />
      </>
    )
  }

  const { account } = session
  return (
    <>
      <a className="skip-link" href="#main">Skip to content</a>
      <header className="site-header">
        <div className="header-inner">
          <a href="#recipients" className="brand">
            <img src={logo} alt="Wiremit" width={129} height={32} />
          </a>
          <nav aria-label="Main">
            <ul>
              {(Object.keys(VIEWS) as View[]).map((v) => (
                <li key={v}>
                  <a href={`#${v}`} aria-current={view === v ? 'page' : undefined}>{VIEWS[v]}</a>
                </li>
              ))}
            </ul>
          </nav>
          <div className="account-menu">
            <span className="muted signed-in-as">{account.fullName}</span>
            <button type="button" className="button-secondary" onClick={signOut} disabled={signingOut}>
              {signingOut ? 'Signing out…' : 'Sign out'}
            </button>
          </div>
        </div>
      </header>

      <main id="main" ref={mainRef} className="container">
        <ErrorBanner message={signOutError} onDismiss={() => setSignOutError(null)} />
        {view === 'recipients' && <RecipientsPage />}
        {view === 'transfers' && <TransfersPage onAddRecipient={() => { window.location.hash = 'recipients' }} />}
        {view === 'account' && (
          <AccountPage
            account={account}
            onAccountChanged={(updated) => setSession({ state: 'signed-in', account: updated })}
          />
        )}
      </main>
      <Footer />
    </>
  )
}

function Footer() {
  return (
    <footer className="site-footer">
      <p>
        Take-home practical project, not a live Wiremit service. Transfers are recorded only;
        no payment provider is connected.
      </p>
    </footer>
  )
}
