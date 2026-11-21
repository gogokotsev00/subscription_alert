import type {
  Category,
  Item,
  ItemKind,
  ItemRequest,
  MonthForecast,
  NotificationList,
  Settings,
  UpcomingPayments,
  User,
} from './types'

/** Error carrying the HTTP status and Spring ProblemDetail fields (`detail`, `errors`). */
export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'

let unauthorizedHandler: (() => void) | null = null

/** Registers a callback invoked whenever the backend answers 401 (session expired). */
export function onUnauthorized(handler: (() => void) | null) {
  unauthorizedHandler = handler
}

function readCookie(name: string): string | null {
  const match = document.cookie.split('; ').find((c) => c.startsWith(`${name}=`))
  return match ? decodeURIComponent(match.slice(name.length + 1)) : null
}

/** Ensures the CSRF cookie exists; the backend issues it on GET /api/auth/csrf. */
async function csrfToken(): Promise<string | null> {
  let token = readCookie(CSRF_COOKIE)
  if (!token) {
    await fetch('/api/auth/csrf', { credentials: 'same-origin' })
    token = readCookie(CSRF_COOKIE)
  }
  return token
}

export async function request<T>(method: string, url: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') {
    const token = await csrfToken()
    if (token) headers[CSRF_HEADER] = token
  }

  const response = await fetch(url, {
    method,
    headers,
    credentials: 'same-origin',
    body: body === undefined ? undefined : JSON.stringify(body),
  })

  if (response.status === 401 && !url.startsWith('/api/auth/login')) unauthorizedHandler?.()
  if (!response.ok) {
    let message = `Request failed (${response.status})`
    let fieldErrors: Record<string, string> = {}
    try {
      const problem = await response.json()
      message = problem.detail ?? message
      fieldErrors = problem.errors ?? {}
    } catch {
      // body was not JSON
    }
    throw new ApiError(response.status, message, fieldErrors)
  }
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export const api = {
  login: (username: string, password: string) => request<User>('POST', '/api/auth/login', { username, password }),
  logout: () => request<void>('POST', '/api/auth/logout'),
  me: () => request<User>('GET', '/api/auth/me'),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('PUT', '/api/auth/password', { currentPassword, newPassword }),

  items: (kind?: ItemKind) => request<Item[]>('GET', kind ? `/api/items?kind=${kind}` : '/api/items'),
  createItem: (item: ItemRequest) => request<Item>('POST', '/api/items', item),
  updateItem: (id: number, item: ItemRequest) => request<Item>('PUT', `/api/items/${id}`, item),
  deleteItem: (id: number) => request<void>('DELETE', `/api/items/${id}`),

  categories: () => request<Category[]>('GET', '/api/categories'),
  createCategory: (name: string, color: string) => request<Category>('POST', '/api/categories', { name, color }),
  updateCategory: (id: number, name: string, color: string) =>
    request<Category>('PUT', `/api/categories/${id}`, { name, color }),
  deleteCategory: (id: number) => request<void>('DELETE', `/api/categories/${id}`),

  forecast: (month?: string) => request<MonthForecast>('GET', month ? `/api/forecast?month=${month}` : '/api/forecast'),
  upcoming: (days = 30) => request<UpcomingPayments>('GET', `/api/upcoming?days=${days}`),

  settings: () => request<Settings>('GET', '/api/settings'),
  updateSettings: (settings: Settings) => request<Settings>('PUT', '/api/settings', settings),

  notifications: () => request<NotificationList>('GET', '/api/notifications'),
  markNotificationRead: (id: number) => request<unknown>('POST', `/api/notifications/${id}/read`),
  markAllNotificationsRead: () => request<void>('POST', '/api/notifications/read-all'),
}
