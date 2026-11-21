import { Link } from 'react-router'
import { api } from '../api/client'
import type { MonthForecast, Totals, UpcomingPayments } from '../api/types'
import { AlertBanner } from '../components/AlertBanner'
import { CategoryChip } from '../components/CategoryChip'
import { PaymentList } from '../components/PaymentList'
import { SensitiveMoney } from '../components/SensitiveMoney'
import { formatDate, formatMoney, formatMonth } from '../lib/format'
import { useCurrency } from '../lib/session'
import { useAsync } from '../lib/useAsync'

interface Data {
  forecast: MonthForecast
  upcoming: UpcomingPayments
}

export function DashboardPage() {
  const currency = useCurrency()
  const { data, error, loading } = useAsync<Data>(async () => {
    const [forecast, upcoming] = await Promise.all([api.forecast(), api.upcoming(30)])
    return { forecast, upcoming }
  })

  if (error) return <p className="error">Could not load dashboard: {error.message}</p>
  if (loading && !data) return <p className="muted">Loading…</p>
  if (!data) return null
  const { forecast, upcoming } = data

  return (
    <div className="stack">
      <AlertBanner upcoming={upcoming} currency={currency} />

      <h1>{formatMonth(forecast.month)}</h1>
      <div className="grid-2">
        <SummaryCard
          title="Left this month (cash flow)"
          hint="What is actually charged this calendar month – yearly payments count in full in the month they renew."
          totals={forecast.cashFlow}
          currency={currency}
        />
        <SummaryCard
          title="Left per month (budget)"
          hint="Average month – yearly payments are spread evenly (÷ 12)."
          totals={forecast.budget}
          currency={currency}
        />
      </div>

      <div className="grid-2">
        <section className="card">
          <h2>Upcoming payments (30 days)</h2>
          <PaymentList payments={upcoming.payments} currency={currency} emptyText="Nothing due in the next 30 days." />
        </section>
        <section className="stack">
          <div className="card">
            <h2>Expiring soon</h2>
            {upcoming.expiring.length === 0 ? (
              <p className="muted">No subscriptions are about to expire.</p>
            ) : (
              <ul className="plain">
                {upcoming.expiring.map((e) => (
                  <li key={e.itemId} className="expiring">
                    ⌛ <strong>{e.name}</strong> expires {formatDate(e.expirationDate)} ({e.daysUntil} days)
                  </li>
                ))}
              </ul>
            )}
          </div>
          <div className="card">
            <h2>By category</h2>
            <table className="table">
              <thead>
                <tr>
                  <th>Category</th>
                  <th className="num">This month</th>
                  <th className="num">Monthly avg</th>
                </tr>
              </thead>
              <tbody>
                {forecast.categories.map((c) => (
                  <tr key={c.category?.id ?? 'none'}>
                    <td>
                      <CategoryChip category={c.category} />
                    </td>
                    <td className="num">{formatMoney(c.dueThisMonth, currency)}</td>
                    <td className="num">{formatMoney(c.monthlyEquivalent, currency)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            {forecast.categories.length === 0 && (
              <p className="muted">
                No expenses yet – <Link to="/subscriptions">add a subscription</Link> or{' '}
                <Link to="/budget">a bill</Link>.
              </p>
            )}
          </div>
        </section>
      </div>
    </div>
  )
}

function SummaryCard({ title, hint, totals, currency }: { title: string; hint: string; totals: Totals; currency: string }) {
  return (
    <section className="card summary" aria-label={title}>
      <h2>{title}</h2>
      <p className={`big ${totals.left < 0 ? 'amount-negative' : 'amount-positive'}`}>
        <SensitiveMoney amount={totals.left} currency={currency} />
      </p>
      <dl className="totals">
        <dt>Income</dt>
        <dd>
          <SensitiveMoney amount={totals.income} currency={currency} />
        </dd>
        <dt>Bills</dt>
        <dd>− {formatMoney(totals.bills, currency)}</dd>
        <dt>Subscriptions</dt>
        <dd>− {formatMoney(totals.subscriptions, currency)}</dd>
      </dl>
      <p className="muted small">{hint}</p>
    </section>
  )
}
