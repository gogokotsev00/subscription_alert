import { describe, expect, it } from 'vitest'
import { currentMonth, formatMoney, relativeDays, shiftMonth, urgencyClass } from './format'

describe('format helpers', () => {
  it('shifts months across year boundaries', () => {
    expect(shiftMonth('2026-12', 1)).toBe('2027-01')
    expect(shiftMonth('2026-01', -1)).toBe('2025-12')
    expect(shiftMonth('2026-05', 14)).toBe('2027-07')
  })

  it('formats the current month as YYYY-MM', () => {
    expect(currentMonth(new Date(2026, 0, 31))).toBe('2026-01')
  })

  it('describes days until a payment', () => {
    expect(relativeDays(0)).toBe('Due today')
    expect(relativeDays(1)).toBe('Due tomorrow')
    expect(relativeDays(5)).toBe('In 5 days')
    expect(relativeDays(-1)).toBe('1 day ago')
  })

  it('falls back gracefully for unknown currency codes', () => {
    expect(formatMoney(12.5, 'EUR')).toMatch(/12[.,]50/)
    expect(formatMoney(12.5, 'XX')).toBe('12.50 XX')
  })

  it('maps urgency to css classes', () => {
    expect(urgencyClass('CRITICAL')).toBe('urgency-critical')
  })
})
