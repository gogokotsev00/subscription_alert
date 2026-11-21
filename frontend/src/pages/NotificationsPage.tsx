import { api } from '../api/client'
import { formatDate } from '../lib/format'
import { useAsync } from '../lib/useAsync'

export function NotificationsPage() {
  const { data, error, reload } = useAsync(() => api.notifications())

  async function markRead(id: number) {
    await api.markNotificationRead(id)
    reload()
  }

  async function markAll() {
    await api.markAllNotificationsRead()
    reload()
  }

  return (
    <div className="stack">
      <div className="page-head">
        <h1>Notifications</h1>
        {data && data.unreadCount > 0 && (
          <button className="secondary" onClick={() => void markAll()}>
            Mark all as read
          </button>
        )}
      </div>
      {error && <p className="error">Could not load: {error.message}</p>}
      {data?.notifications.length === 0 && <p className="muted">No notifications yet.</p>}
      <ul className="plain stack">
        {data?.notifications.map((n) => (
          <li key={n.id} className={`card notification ${n.read ? 'read' : 'unread'}`}>
            <div>
              <strong>
                {n.type === 'EXPIRING' ? '⌛' : '💳'} {n.title}
              </strong>
              <p>{n.message}</p>
              <span className="muted small">
                Due {formatDate(n.dueDate)}
                {n.emailStatus === 'SENT' && ' · e-mailed'}
                {n.emailStatus === 'FAILED' && ' · e-mail failed'}
              </span>
            </div>
            {!n.read && (
              <button className="link" onClick={() => void markRead(n.id)}>
                Mark read
              </button>
            )}
          </li>
        ))}
      </ul>
    </div>
  )
}
