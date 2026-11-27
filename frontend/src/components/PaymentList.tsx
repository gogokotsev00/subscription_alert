import type { PaymentOccurrence } from '../api/types'
import { formatDate, formatMoney, urgencyClass } from '../lib/format'
import { CategoryChip } from './CategoryChip'
import { SensitiveMoney } from './SensitiveMoney'
import { UrgencyBadge } from './UrgencyBadge'

interface Props {
  payments: PaymentOccurrence[]
  currency: string
  emptyText: string
}

export function PaymentList({ payments, currency, emptyText }: Props) {
  if (payments.length === 0) return <p className="muted">{emptyText}</p>
  return (
    <ul className="payment-list">
      {payments.map((p) => (
        <li key={`${p.itemId}-${p.date}`} className={`payment ${urgencyClass(p.urgency)}`}>
          <div>
            <div className="payment-name">
              {p.name} {p.kind === 'INCOME' && <span className="kind-income">income</span>}
            </div>
            <div className="muted small">
              {formatDate(p.date)} <CategoryChip category={p.category} />
            </div>
          </div>
          <div className="payment-right">
            <span className={p.kind === 'INCOME' ? 'amount-positive' : 'amount'}>
              {p.kind === 'INCOME' ? <SensitiveMoney amount={p.amount} currency={currency} /> : formatMoney(p.amount, currency)}
            </span>
            {p.kind !== 'INCOME' && p.daysUntil >= 0 && <UrgencyBadge urgency={p.urgency} daysUntil={p.daysUntil} />}
            {p.daysUntil < 0 && <span className="paid-status">{p.kind === 'INCOME' ? 'Received' : 'Paid'}</span>}
          </div>
        </li>
      ))}
    </ul>
  )
}
