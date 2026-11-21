import { formatMoney } from '../lib/format'
import { usePrivacy } from '../lib/privacy'

/** Formats income-related money, replacing it with dots while "Hide salary" is active. */
export function SensitiveMoney({ amount, currency }: { amount: number; currency: string }) {
  const { hideIncome } = usePrivacy()
  if (!hideIncome) return <>{formatMoney(amount, currency)}</>
  return (
    <span className="masked-amount" aria-label="Hidden amount">
      ••••••
    </span>
  )
}
