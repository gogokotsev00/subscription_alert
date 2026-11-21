import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import type { MonthForecast, Settings, UpcomingPayments } from './api/types'
import { json, mockFetch } from './test/fetchMock'

const settings: Settings = {
  currency: 'EUR',
  timeZone: 'Europe/Berlin',
  warningDays: 14,
  dangerDays: 7,
  criticalDays: 3,
  email: null,
  emailNotifications: false,
}

const streaming = { id: 2, name: 'Streaming', color: '#db2777' }

const forecast: MonthForecast = {
  month: '2026-11',
  cashFlow: { income: 2000, bills: 900, subscriptions: 170, expenses: 1070, left: 930 },
  budget: { income: 2000, bills: 900, subscriptions: 60, expenses: 960, left: 1040 },
  categories: [{ category: streaming, dueThisMonth: 50, monthlyEquivalent: 50 }],
  payments: [],
}

const upcoming: UpcomingPayments = {
  today: '2026-11-21',
  horizonDays: 30,
  alert: { count: 1, total: 50, withinDays: 7 },
  payments: [
    {
      itemId: 7,
      name: 'Netflix',
      kind: 'SUBSCRIPTION',
      date: '2026-11-23',
      amount: 50,
      category: streaming,
      daysUntil: 2,
      urgency: 'CRITICAL',
    },
  ],
  expiring: [{ itemId: 8, name: 'Gym', expirationDate: '2026-12-01', daysUntil: 10 }],
}

const loggedInRoutes = {
  '/api/settings': settings,
  '/api/forecast': forecast,
  '/api/upcoming': upcoming,
  '/api/notifications': { unreadCount: 3, notifications: [] },
}

afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
  window.history.pushState({}, '', '/')
})

describe('App', () => {
  it('shows the login form when not authenticated and logs in', async () => {
    let loggedIn = false
    mockFetch({
      ...loggedInRoutes,
      '/api/auth/me': () => (loggedIn ? json({ id: 1, username: 'alice' }) : json({ detail: 'no' }, 401)),
      '/api/auth/csrf': () => {
        document.cookie = 'XSRF-TOKEN=t; path=/'
        return json({})
      },
      'POST /api/auth/login': (init?: RequestInit) => {
        const body = JSON.parse(init!.body as string)
        if (body.password !== 'secret123') return json({ detail: 'Invalid username or password' }, 401)
        loggedIn = true
        return json({ id: 1, username: 'alice' })
      },
    })
    render(<App />)
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Username'), 'alice')
    await user.type(screen.getByLabelText('Password'), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username or password')

    await user.clear(screen.getByLabelText('Password'))
    await user.type(screen.getByLabelText('Password'), 'secret123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('alice')).toBeInTheDocument()
    expect(await screen.findByLabelText('Left this month (cash flow)')).toBeInTheDocument()
  })

  it('renders the dashboard with left-over money, alerts and upcoming payments', async () => {
    mockFetch({ ...loggedInRoutes, '/api/auth/me': { id: 1, username: 'alice' } })
    render(<App />)

    const cashFlow = await screen.findByLabelText('Left this month (cash flow)')
    expect(within(cashFlow).getByText(/930/)).toHaveClass('amount-positive')
    expect(within(screen.getByLabelText('Left per month (budget)')).getByText(/1[.,]?040/)).toBeInTheDocument()

    expect(screen.getByRole('alert')).toHaveTextContent('1 payment due within 7 days')
    const netflix = screen.getByText('Netflix').closest('li')!
    expect(netflix).toHaveClass('urgency-critical')
    expect(netflix).toHaveTextContent('In 2 days')
    expect(screen.getByText(/Gym/).closest('li')).toHaveTextContent('expires')
    expect(await screen.findByLabelText('Notifications (3 unread)')).toBeInTheDocument()
  })

  it('shows a negative balance in red', async () => {
    mockFetch({
      ...loggedInRoutes,
      '/api/auth/me': { id: 1, username: 'alice' },
      '/api/forecast': { ...forecast, cashFlow: { ...forecast.cashFlow, left: -25 } },
    })
    render(<App />)
    const cashFlow = await screen.findByLabelText('Left this month (cash flow)')
    expect(within(cashFlow).getByText(/25/)).toHaveClass('amount-negative')
  })

  it('hides salary, income and money left until shown again', async () => {
    mockFetch({ ...loggedInRoutes, '/api/auth/me': { id: 1, username: 'alice' } })
    const { unmount } = render(<App />)
    const user = userEvent.setup()

    const cashFlow = await screen.findByLabelText('Left this month (cash flow)')
    await user.click(screen.getByRole('button', { name: /Hide salary/ }))

    expect(within(cashFlow).getAllByLabelText('Hidden amount')).toHaveLength(2)
    expect(cashFlow).not.toHaveTextContent(/930|2[.,]?000/)
    expect(cashFlow).toHaveTextContent(/900/)
    expect(screen.getByRole('button', { name: /Show salary/ })).toHaveAttribute('aria-pressed', 'true')

    unmount()
    render(<App />)
    const restored = await screen.findByLabelText('Left this month (cash flow)')
    expect(within(restored).getAllByLabelText('Hidden amount')).toHaveLength(2)

    await user.click(screen.getByRole('button', { name: /Show salary/ }))
    expect(restored).toHaveTextContent(/930/)
    expect(within(restored).queryByLabelText('Hidden amount')).not.toBeInTheDocument()
  })
})
