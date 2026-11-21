export type ItemKind = 'INCOME' | 'BILL' | 'SUBSCRIPTION'
export type BillingCycle = 'MONTHLY' | 'YEARLY'
export type Urgency = 'NONE' | 'WARNING' | 'HIGH' | 'CRITICAL'

export interface User {
  id: number
  username: string
}

export interface Category {
  id: number
  name: string
  color: string
}

export interface Item {
  id: number
  kind: ItemKind
  name: string
  amount: number
  billingCycle: BillingCycle
  startDate: string
  expirationDate: string | null
  category: Category | null
  active: boolean
  notes: string | null
  url: string | null
  monthlyEquivalent: number
  nextPaymentDate: string | null
  daysUntilNextPayment: number | null
  urgency: Urgency
  expiresSoon: boolean
}

export interface ItemRequest {
  kind: ItemKind
  name: string
  amount: string
  billingCycle: BillingCycle
  startDate: string
  expirationDate: string | null
  categoryId: number | null
  active: boolean
  notes: string | null
  url: string | null
}

export interface Totals {
  income: number
  bills: number
  subscriptions: number
  expenses: number
  left: number
}

export interface PaymentOccurrence {
  itemId: number
  name: string
  kind: ItemKind
  date: string
  amount: number
  category: Category | null
  daysUntil: number
  urgency: Urgency
}

export interface CategoryBreakdown {
  category: Category | null
  dueThisMonth: number
  monthlyEquivalent: number
}

export interface MonthForecast {
  month: string
  cashFlow: Totals
  budget: Totals
  categories: CategoryBreakdown[]
  payments: PaymentOccurrence[]
}

export interface UpcomingPayments {
  today: string
  horizonDays: number
  alert: { count: number; total: number; withinDays: number }
  payments: PaymentOccurrence[]
  expiring: { itemId: number; name: string; expirationDate: string; daysUntil: number }[]
}

export interface Settings {
  currency: string
  timeZone: string
  warningDays: number
  dangerDays: number
  criticalDays: number
  email: string | null
  emailNotifications: boolean
}

export interface AppNotification {
  id: number
  itemId: number
  type: 'UPCOMING_PAYMENT' | 'EXPIRING'
  dueDate: string
  title: string
  message: string
  amount: number | null
  read: boolean
  createdAt: string
  emailStatus: 'PENDING' | 'SENT' | 'FAILED' | 'SKIPPED'
}

export interface NotificationList {
  unreadCount: number
  notifications: AppNotification[]
}
