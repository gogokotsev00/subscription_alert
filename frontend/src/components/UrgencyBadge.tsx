import type { Urgency } from '../api/types'
import { relativeDays, urgencyClass, urgencyIcon, urgencyLabel } from '../lib/format'

interface Props {
  urgency: Urgency
  daysUntil: number | null
}

/** Colour + icon + text, so the alert does not rely on colour alone. */
export function UrgencyBadge({ urgency, daysUntil }: Props) {
  const text = daysUntil === null ? urgencyLabel[urgency] : relativeDays(daysUntil)
  return (
    <span className={`badge ${urgencyClass(urgency)}`} title={urgencyLabel[urgency]}>
      <span aria-hidden="true">{urgencyIcon[urgency]}</span> {text}
    </span>
  )
}
