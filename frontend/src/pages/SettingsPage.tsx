import { useState, type SubmitEvent } from 'react'
import { api, ApiError } from '../api/client'
import type { Settings } from '../api/types'
import { useSession } from '../lib/session'

export function SettingsPage() {
  const { settings, refreshSettings } = useSession()
  const [form, setForm] = useState<Settings | null>(settings)
  const [message, setMessage] = useState<string>()
  const [errors, setErrors] = useState<Record<string, string>>({})

  if (!form) return <p className="muted">Loading…</p>

  const set = <K extends keyof Settings>(key: K, value: Settings[K]) => setForm({ ...form, [key]: value })

  async function save(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    setMessage(undefined)
    try {
      await api.updateSettings({ ...form!, email: form!.email?.trim() || null })
      await refreshSettings()
      setErrors({})
      setMessage('Settings saved.')
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors)
        setMessage(err.message)
      }
    }
  }

  return (
    <div className="stack">
      <h1>Settings</h1>
      <form className="card form" onSubmit={save} aria-label="Settings">
        <h2>General</h2>
        <div className="form-grid">
          <label>
            Currency (ISO code)
            <input value={form.currency} maxLength={3} onChange={(e) => set('currency', e.target.value.toUpperCase())} />
            {errors.currency && <span className="field-error">{errors.currency}</span>}
          </label>
          <label>
            Time zone
            <input value={form.timeZone} onChange={(e) => set('timeZone', e.target.value)} />
            <button
              type="button"
              className="link"
              onClick={() => set('timeZone', Intl.DateTimeFormat().resolvedOptions().timeZone)}
            >
              Use browser time zone
            </button>
            {errors.timeZone && <span className="field-error">{errors.timeZone}</span>}
          </label>
        </div>
        <h2>Alerts</h2>
        <p className="muted small">
          A payment is highlighted amber when it is within the warning window, light red within the danger window and
          strong red within the critical window. Reminders are created for payments inside the danger window.
        </p>
        <div className="form-grid">
          <label>
            Warning (days)
            <input type="number" min={0} max={365} value={form.warningDays} onChange={(e) => set('warningDays', Number(e.target.value))} />
          </label>
          <label>
            Danger (days)
            <input type="number" min={0} max={365} value={form.dangerDays} onChange={(e) => set('dangerDays', Number(e.target.value))} />
          </label>
          <label>
            Critical (days)
            <input type="number" min={0} max={365} value={form.criticalDays} onChange={(e) => set('criticalDays', Number(e.target.value))} />
          </label>
        </div>
        {errors.thresholdOrderValid && <p className="field-error">{errors.thresholdOrderValid}</p>}
        <h2>E-mail reminders</h2>
        <div className="form-grid">
          <label>
            E-mail address
            <input type="email" value={form.email ?? ''} onChange={(e) => set('email', e.target.value)} />
            {(errors.email || errors.emailPresentWhenEnabled) && (
              <span className="field-error">{errors.email ?? errors.emailPresentWhenEnabled}</span>
            )}
          </label>
          <label className="checkbox">
            <input
              type="checkbox"
              checked={form.emailNotifications}
              onChange={(e) => set('emailNotifications', e.target.checked)}
            />{' '}
            Send reminders by e-mail (requires SMTP to be configured on the server)
          </label>
        </div>
        {message && <p role="status">{message}</p>}
        <div className="actions">
          <button type="submit">Save settings</button>
        </div>
      </form>
      <PasswordForm />
    </div>
  )
}

function PasswordForm() {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [message, setMessage] = useState<string>()

  async function submit(e: SubmitEvent<HTMLFormElement>) {
    e.preventDefault()
    try {
      await api.changePassword(current, next)
      setCurrent('')
      setNext('')
      setMessage('Password changed.')
    } catch (err) {
      setMessage(err instanceof ApiError ? (err.fieldErrors.newPassword ?? err.message) : 'Failed')
    }
  }

  return (
    <form className="card form" onSubmit={submit} aria-label="Change password">
      <h2>Change password</h2>
      <div className="form-grid">
        <label>
          Current password
          <input type="password" value={current} onChange={(e) => setCurrent(e.target.value)} autoComplete="current-password" required />
        </label>
        <label>
          New password (min. 8 characters)
          <input type="password" value={next} onChange={(e) => setNext(e.target.value)} autoComplete="new-password" minLength={8} required />
        </label>
      </div>
      {message && <p role="status">{message}</p>}
      <div className="actions">
        <button type="submit">Change password</button>
      </div>
    </form>
  )
}
