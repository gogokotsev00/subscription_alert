import { useState } from 'react'
import { api } from '../api/client'
import type { ItemKind } from '../api/types'
import { PaymentList } from '../components/PaymentList'
import { SensitiveMoney } from '../components/SensitiveMoney'
import { currentMonth, formatMoney, formatMonth, shiftMonth } from '../lib/format'
import { useCurrency } from '../lib/session'
import { useAsync } from '../lib/useAsync'

const paymentGroups: { kind: ItemKind; title: string; emptyText: string }[] = [
  { kind: 'INCOME', title: 'Income', emptyText: 'No income this month.' },
  { kind: 'BILL', title: 'Bill', emptyText: 'No bills this month.' },
  { kind: 'SUBSCRIPTION', title: 'Subscription', emptyText: 'No subscriptions this month.' },
]

/** Month-by-month view of every payment and payday, with that month's cash-flow balance. */
export function CalendarPage() {
  const currency = useCurrency()
  const [month, setMonth] = useState(currentMonth())
  const { data, error } = useAsync(() => api.forecast(month), [month])

  return (
    <div className="stack">
      <div className="page-head">
        <button className="secondary" onClick={() => setMonth(shiftMonth(month, -1))} aria-label="Previous month">
          ←
        </button>
        <h1>{formatMonth(month)}</h1>
        <button className="secondary" onClick={() => setMonth(shiftMonth(month, 1))} aria-label="Next month">
          →
        </button>
      </div>
      {error && <p className="error">Could not load: {error.message}</p>}
      {data && (
        <>
          <div className="card">
            In:{' '}
            <strong className="amount-positive">
              <SensitiveMoney amount={data.cashFlow.income} currency={currency} />
            </strong>{' '}
            · Out: <strong>{formatMoney(data.cashFlow.expenses, currency)}</strong> · Left:{' '}
            <strong className={data.cashFlow.left < 0 ? 'amount-negative' : 'amount-positive'}>
              <SensitiveMoney amount={data.cashFlow.left} currency={currency} />
            </strong>
          </div>
          {paymentGroups.map(({ kind, title, emptyText }) => (
            <section key={kind} className="card" aria-label={title}>
              <h2>{title}</h2>
              <PaymentList
                payments={data.payments
                  .filter((payment) => payment.kind === kind)
                  .sort((a, b) => a.name.localeCompare(b.name, undefined, { sensitivity: 'base' }))}
                currency={currency}
                emptyText={emptyText}
              />
            </section>
          ))}
        </>
      )}
    </div>
  )
}
