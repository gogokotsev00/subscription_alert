import { createContext, useCallback, useContext, useState, type ReactNode } from 'react'

const STORAGE_KEY = 'subalert.hideIncome'

interface Privacy {
  hideIncome: boolean
  toggleHideIncome: () => void
}

const PrivacyContext = createContext<Privacy>({ hideIncome: false, toggleHideIncome: () => {} })

function readStored(): boolean {
  try {
    return localStorage.getItem(STORAGE_KEY) === 'true'
  } catch {
    return false
  }
}

export function PrivacyProvider({ children }: { children: ReactNode }) {
  const [hideIncome, setHideIncome] = useState(readStored)

  const toggleHideIncome = useCallback(() => {
    setHideIncome((hidden) => {
      const next = !hidden
      try {
        localStorage.setItem(STORAGE_KEY, String(next))
      } catch {
        // Storage may be unavailable (e.g. private mode); the toggle still works for this tab.
      }
      return next
    })
  }, [])

  return <PrivacyContext.Provider value={{ hideIncome, toggleHideIncome }}>{children}</PrivacyContext.Provider>
}

// oxlint-disable-next-line react/only-export-components
export function usePrivacy(): Privacy {
  return useContext(PrivacyContext)
}
