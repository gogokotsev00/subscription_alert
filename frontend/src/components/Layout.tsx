import { useEffect, useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { api } from '../api/client'
import { usePrivacy } from '../lib/privacy'
import { useSession } from '../lib/session'

const links = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/subscriptions', label: 'Subscriptions' },
  { to: '/budget', label: 'Income & Bills' },
  { to: '/calendar', label: 'Calendar' },
  { to: '/categories', label: 'Categories' },
  { to: '/settings', label: 'Settings' },
]

/** Poll interval for the unread-notification badge. */
const POLL_MS = 60_000

export function Layout() {
  const { user, logout } = useSession()
  const { hideIncome, toggleHideIncome } = usePrivacy()
  const location = useLocation()
  const [unread, setUnread] = useState(0)

  useEffect(() => {
    let active = true
    const poll = () =>
      api
        .notifications()
        .then((n) => active && setUnread(n.unreadCount))
        .catch(() => undefined)
    poll()
    const timer = setInterval(poll, POLL_MS)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [location.pathname])

  return (
    <div className="app">
      <header className="topbar">
        <span className="brand">💸 Subscription Alert</span>
        <nav>
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} end={l.end}>
              {l.label}
            </NavLink>
          ))}
          <NavLink to="/notifications" className="bell" aria-label={`Notifications (${unread} unread)`}>
            🔔{unread > 0 && <span className="bell-count">{unread}</span>}
          </NavLink>
        </nav>
        <span className="user">
          <button className="secondary privacy-toggle" aria-pressed={hideIncome} onClick={toggleHideIncome}>
            {hideIncome ? '👁 Show salary' : '🙈 Hide salary'}
          </button>{' '}
          {user?.username}{' '}
          <button className="link" onClick={() => void logout()}>
            Log out
          </button>
        </span>
      </header>
      <main className="content">
        <Outlet />
      </main>
    </div>
  )
}
