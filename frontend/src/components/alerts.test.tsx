import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { PaymentOccurrence, UpcomingPayments } from '../api/types'
import { AlertBanner } from './AlertBanner'
import { PaymentList } from './PaymentList'
import { UrgencyBadge } from './UrgencyBadge'

const payment = (overrides: Partial<PaymentOccurrence>): PaymentOccurrence => ({
  itemId: 1,
  name: 'Netflix',
  kind: 'SUBSCRIPTION',
  date: '2026-11-21',
  amount: 15.99,
  category: null,
  daysUntil: 0,
  urgency: 'CRITICAL',
  ...overrides,
})

const upcoming = (payments: PaymentOccurrence[], count: number, total: number): UpcomingPayments => ({
  today: '2026-11-21',
  horizonDays: 30,
  alert: { count, total, withinDays: 7 },
  payments,
  expiring: [],
})

describe('UrgencyBadge', () => {
  it('shows text as well as colour for each urgency', () => {
    const { rerender } = render(<UrgencyBadge urgency="CRITICAL" daysUntil={0} />)
    expect(screen.getByText(/Due today/)).toHaveClass('badge', 'urgency-critical')

    rerender(<UrgencyBadge urgency="HIGH" daysUntil={5} />)
    expect(screen.getByText(/In 5 days/)).toHaveClass('urgency-high')

    rerender(<UrgencyBadge urgency="WARNING" daysUntil={1} />)
    expect(screen.getByText(/Due tomorrow/)).toHaveClass('urgency-warning')
  })
})

describe('AlertBanner', () => {
  it('summarises payments due soon as an alert', () => {
    render(
      <AlertBanner
        upcoming={upcoming([payment({ daysUntil: 0 }), payment({ itemId: 2, daysUntil: 4, urgency: 'HIGH' })], 2, 65.99)}
        currency="EUR"
      />,
    )
    const alert = screen.getByRole('alert')
    expect(alert).toHaveTextContent('2 payments due within 7 days')
    expect(alert).toHaveTextContent(/65[.,]99/)
    expect(alert).toHaveTextContent('1 due today!')
  })

  it('shows a calm status when nothing is due', () => {
    render(<AlertBanner upcoming={upcoming([], 0, 0)} currency="EUR" />)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('No payments due in the next 7 days')
  })
})

describe('PaymentList', () => {
  it('colours rows by urgency and hides the badge for income', () => {
    render(
      <PaymentList
        payments={[payment({}), payment({ itemId: 2, name: 'Salary', kind: 'INCOME', urgency: 'NONE', daysUntil: 3 })]}
        currency="EUR"
        emptyText="none"
      />,
    )
    const items = screen.getAllByRole('listitem')
    expect(items[0]).toHaveClass('urgency-critical')
    expect(items[0]).toHaveTextContent('Due today')
    expect(items[1]).toHaveTextContent('income')
    expect(items[1]).not.toHaveTextContent('In 3 days')
    expect(items[1]).not.toHaveTextContent('Received')
  })

  it('marks past expenses as paid and past income as received', () => {
    render(
      <PaymentList
        payments={[
          payment({ daysUntil: -2, urgency: 'NONE' }),
          payment({ itemId: 2, daysUntil: 0 }),
          payment({ itemId: 3, name: 'Salary', kind: 'INCOME', daysUntil: -1, urgency: 'NONE' }),
        ]}
        currency="EUR"
        emptyText="none"
      />,
    )
    const items = screen.getAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Paid')
    expect(items[1]).not.toHaveTextContent('Paid')
    expect(items[2]).toHaveTextContent('Received')
  })

  it('renders the empty text', () => {
    render(<PaymentList payments={[]} currency="EUR" emptyText="Nothing due." />)
    expect(screen.getByText('Nothing due.')).toBeInTheDocument()
  })
})
