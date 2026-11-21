import type { UpcomingPayments } from '../api/types'
import { formatMoney } from '../lib/format'

interface Props {
  upcoming: UpcomingPayments
  currency: string
}

export function AlertBanner({ upcoming, currency }: Props) {
  const { count, total, withinDays } = upcoming.alert
  const dueToday = upcoming.payments.filter((p) => p.daysUntil === 0).length

  if (count === 0) {
    return (
      <div className="banner banner-ok" role="status">
        ✅ No payments due in the next {withinDays} days.
      </div>
    )
  }
  return (
    <div className="banner banner-alert" role="alert">
      <strong>
        ⚠ {count} payment{count === 1 ? '' : 's'} due within {withinDays} days
      </strong>{' '}
      totalling <strong>{formatMoney(total, currency)}</strong>.
      {dueToday > 0 && <span className="banner-today"> {dueToday} due today!</span>}
    </div>
  )
}
