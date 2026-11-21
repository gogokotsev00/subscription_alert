import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { api, onUnauthorized } from '../api/client'
import type { Settings, User } from '../api/types'

interface Session {
  user: User | null
  settings: Settings | null
  checking: boolean
  login: (username: string, password: string) => Promise<void>
  logout: () => Promise<void>
  refreshSettings: () => Promise<void>
}

const SessionContext = createContext<Session | null>(null)

export function SessionProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [settings, setSettings] = useState<Settings | null>(null)
  const [checking, setChecking] = useState(true)

  const refreshSettings = useCallback(async () => setSettings(await api.settings()), [])

  useEffect(() => {
    onUnauthorized(() => {
      setUser(null)
      setSettings(null)
    })
    api
      .me()
      .then(async (me) => {
        setUser(me)
        setSettings(await api.settings())
      })
      .catch(() => setUser(null))
      .finally(() => setChecking(false))
    return () => onUnauthorized(null)
  }, [])

  const login = useCallback(async (username: string, password: string) => {
    const me = await api.login(username, password)
    setSettings(await api.settings())
    setUser(me)
  }, [])

  const logout = useCallback(async () => {
    try {
      await api.logout()
    } finally {
      setUser(null)
      setSettings(null)
    }
  }, [])

  return (
    <SessionContext.Provider value={{ user, settings, checking, login, logout, refreshSettings }}>
      {children}
    </SessionContext.Provider>
  )
}

// oxlint-disable-next-line react/only-export-components
export function useSession(): Session {
  const session = useContext(SessionContext)
  if (!session) throw new Error('useSession must be used inside <SessionProvider>')
  return session
}

/** Currency of the logged-in user (falls back to EUR before settings are loaded). */
// oxlint-disable-next-line react/only-export-components
export function useCurrency(): string {
  return useSession().settings?.currency ?? 'EUR'
}
