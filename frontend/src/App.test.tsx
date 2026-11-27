import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import type { Item, MonthForecast, Settings, UpcomingPayments } from './api/types'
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

  it('groups calendar payments under Income, Bill, and Subscription in that order', async () => {
    const pastPayment = { date: '2026-11-20', amount: 100, category: null, daysUntil: -1, urgency: 'NONE' } as const
    mockFetch({
      ...loggedInRoutes,
      '/api/auth/me': { id: 1, username: 'alice' },
      '/api/forecast': {
        ...forecast,
        payments: [
          { ...upcoming.payments[0], itemId: 3, name: 'Netflix' },
          { ...upcoming.payments[0], itemId: 4, name: 'Adobe', kind: 'SUBSCRIPTION' },
          { ...pastPayment, itemId: 1, kind: 'BILL', name: 'Rent' },
          { ...pastPayment, itemId: 5, kind: 'BILL', name: 'Electricity' },
          { ...pastPayment, itemId: 2, kind: 'INCOME', name: 'Salary' },
          { ...pastPayment, itemId: 6, kind: 'INCOME', name: 'Bonus' },
        ],
      },
    })
    window.history.pushState({}, '', '/calendar')
    render(<App />)

    const headings = await screen.findAllByRole('heading', { level: 2 })
    expect(headings.map((heading) => heading.textContent)).toEqual(['Income', 'Bill', 'Subscription'])
    expect(
      within(screen.getByRole('region', { name: 'Income' }))
        .getAllByRole('listitem')
        .map((item) => item.textContent),
    ).toEqual([expect.stringContaining('Bonus'), expect.stringContaining('Salary')])
    expect(
      within(screen.getByRole('region', { name: 'Bill' }))
        .getAllByRole('listitem')
        .map((item) => item.textContent),
    ).toEqual([expect.stringContaining('Electricity'), expect.stringContaining('Rent')])
    expect(
      within(screen.getByRole('region', { name: 'Subscription' }))
        .getAllByRole('listitem')
        .map((item) => item.textContent),
    ).toEqual([expect.stringContaining('Adobe'), expect.stringContaining('Netflix')])
    expect(within(screen.getByRole('region', { name: 'Income' })).getAllByText('Received')).toHaveLength(2)
    expect(within(screen.getByRole('region', { name: 'Bill' })).getAllByText('Paid')).toHaveLength(2)
  })

  it('keeps all three calendar sections visible when the month is empty', async () => {
    mockFetch({ ...loggedInRoutes, '/api/auth/me': { id: 1, username: 'alice' } })
    window.history.pushState({}, '', '/calendar')
    render(<App />)

    expect(await screen.findByRole('region', { name: 'Income' })).toHaveTextContent('No income this month.')
    expect(screen.getByRole('region', { name: 'Bill' })).toHaveTextContent('No bills this month.')
    expect(screen.getByRole('region', { name: 'Subscription' })).toHaveTextContent('No subscriptions this month.')
  })

  it.each(['/subscriptions', '/budget'])('sorts %s by name, amount, and next payment in both directions', async (path) => {
    const base: Item = {
      id: 1,
      name: 'Zebra',
      kind: path === '/subscriptions' ? 'SUBSCRIPTION' : 'BILL',
      amount: 2,
      billingCycle: 'MONTHLY',
      startDate: '2026-01-01',
      expirationDate: null,
      category: null,
      active: true,
      notes: null,
      url: null,
      monthlyEquivalent: 2,
      nextPaymentDate: '2027-01-02',
      daysUntilNextPayment: 30,
      urgency: 'NONE',
      expiresSoon: false,
    }
    const items: Item[] = [
      base,
      {
        ...base,
        id: 2,
        name: 'alpha',
        kind: path === '/budget' ? 'INCOME' : base.kind,
        amount: 100,
        nextPaymentDate: '2026-12-31',
      },
      { ...base, id: 3, name: 'Beta', amount: 10, nextPaymentDate: '2027-01-01' },
      { ...base, id: 4, name: 'Dormant', amount: 0, active: false, nextPaymentDate: null, daysUntilNextPayment: null },
    ]
    mockFetch({
      ...loggedInRoutes,
      '/api/auth/me': { id: 1, username: 'alice' },
      '/api/items': items,
      '/api/categories': [],
    })
    window.history.pushState({}, '', path)
    render(<App />)
    const user = userEvent.setup()
    const table = await screen.findByRole('table')
    const names = () =>
      within(table)
        .getAllByRole('row')
        .slice(1)
        .map((row) => within(row).getAllByRole('cell')[0].textContent)
    expect(names()).toEqual(['Zebra', 'alpha', 'Beta', 'Dormant (paused)'])

    await user.click(within(table).getByRole('button', { name: 'Name' }))
    expect(names()).toEqual(['alpha', 'Beta', 'Dormant (paused)', 'Zebra'])
    expect(within(table).getByRole('columnheader', { name: /Name/ })).toHaveAttribute('aria-sort', 'ascending')
    await user.click(within(table).getByRole('button', { name: 'Name' }))
    expect(names()).toEqual(['Zebra', 'Dormant (paused)', 'Beta', 'alpha'])
    expect(within(table).getByRole('columnheader', { name: /Name/ })).toHaveAttribute('aria-sort', 'descending')

    await user.click(within(table).getByRole('button', { name: 'Amount' }))
    expect(names()).toEqual(['Dormant (paused)', 'Zebra', 'Beta', 'alpha'])
    expect(within(table).getByRole('columnheader', { name: /Name/ })).not.toHaveAttribute('aria-sort')
    await user.click(within(table).getByRole('button', { name: 'Amount' }))
    expect(names()).toEqual(['alpha', 'Beta', 'Zebra', 'Dormant (paused)'])

    await user.click(within(table).getByRole('button', { name: 'Next payment' }))
    expect(names()).toEqual(['alpha', 'Beta', 'Zebra', 'Dormant (paused)'])
    await user.click(within(table).getByRole('button', { name: 'Next payment' }))
    expect(names()).toEqual(['Zebra', 'Beta', 'alpha', 'Dormant (paused)'])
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
