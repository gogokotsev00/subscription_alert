import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import { Layout } from './components/Layout'
import { PrivacyProvider } from './lib/privacy'
import { SessionProvider, useSession } from './lib/session'
import { CalendarPage } from './pages/CalendarPage'
import { CategoriesPage } from './pages/CategoriesPage'
import { DashboardPage } from './pages/DashboardPage'
import { ItemsPage } from './pages/ItemsPage'
import { LoginPage } from './pages/LoginPage'
import { NotificationsPage } from './pages/NotificationsPage'
import { SettingsPage } from './pages/SettingsPage'

const SUBSCRIPTIONS = ['SUBSCRIPTION'] as const
const BUDGET = ['INCOME', 'BILL'] as const

function AppRoutes() {
  const { user, checking } = useSession()
  if (checking) return <p className="muted center">Loading…</p>
  if (!user) return <LoginPage />
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<DashboardPage />} />
        <Route path="subscriptions" element={<ItemsPage title="Subscriptions" kinds={[...SUBSCRIPTIONS]} />} />
        <Route path="budget" element={<ItemsPage title="Income & Bills" kinds={[...BUDGET]} />} />
        <Route path="calendar" element={<CalendarPage />} />
        <Route path="categories" element={<CategoriesPage />} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="settings" element={<SettingsPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  )
}

export default function App() {
  return (
    <SessionProvider>
      <PrivacyProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </PrivacyProvider>
    </SessionProvider>
  )
}
