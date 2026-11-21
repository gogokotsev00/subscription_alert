import type { Urgency } from '../api/types'

export function formatMoney(amount: number, currency: string): string {
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency }).format(amount)
  } catch {
    return `${amount.toFixed(2)} ${currency}`
  }
}

/** Formats an ISO date (YYYY-MM-DD) without time-zone shifting. */
export function formatDate(iso: string): string {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}

export function formatMonth(yearMonth: string): string {
  const [y, m] = yearMonth.split('-').map(Number)
  return new Date(y, m - 1, 1).toLocaleDateString(undefined, { year: 'numeric', month: 'long' })
}

/** Adds [delta] months to a YYYY-MM string. */
export function shiftMonth(yearMonth: string, delta: number): string {
  const [y, m] = yearMonth.split('-').map(Number)
  const total = y * 12 + (m - 1) + delta
  return `${Math.floor(total / 12)}-${String((total % 12) + 1).padStart(2, '0')}`
}

export function currentMonth(now = new Date()): string {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}

export function relativeDays(days: number): string {
  if (days < 0) return `${-days} day${days === -1 ? '' : 's'} ago`
  if (days === 0) return 'Due today'
  if (days === 1) return 'Due tomorrow'
  return `In ${days} days`
}

export const urgencyLabel: Record<Urgency, string> = {
  NONE: 'Scheduled',
  WARNING: 'Coming up',
  HIGH: 'Soon',
  CRITICAL: 'Imminent',
}

export const urgencyIcon: Record<Urgency, string> = {
  NONE: '•',
  WARNING: '⚠',
  HIGH: '⏰',
  CRITICAL: '🔴',
}

export function urgencyClass(urgency: Urgency): string {
  return `urgency-${urgency.toLowerCase()}`
}
