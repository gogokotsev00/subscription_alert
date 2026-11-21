import { afterEach, describe, expect, it, vi } from 'vitest'
import { json, mockFetch } from '../test/fetchMock'
import { api, ApiError, onUnauthorized } from './client'

afterEach(() => {
  vi.unstubAllGlobals()
  onUnauthorized(null)
})

describe('api client', () => {
  it('fetches a CSRF cookie before the first mutating request and sends it as header', async () => {
    const fetch = mockFetch({
      'GET /api/auth/csrf': () => {
        document.cookie = 'XSRF-TOKEN=abc123; path=/'
        return json({ headerName: 'X-XSRF-TOKEN', token: 'masked' })
      },
      'POST /api/categories': { id: 1, name: 'Fun', color: '#ff0000' },
    })

    const created = await api.createCategory('Fun', '#ff0000')

    expect(created.name).toBe('Fun')
    expect(fetch).toHaveBeenCalledTimes(2)
    const [, init] = fetch.mock.calls[1]
    expect((init!.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('abc123')
    expect(init!.body).toBe(JSON.stringify({ name: 'Fun', color: '#ff0000' }))
  })

  it('reuses an existing CSRF cookie and does not send one on GET', async () => {
    document.cookie = 'XSRF-TOKEN=existing; path=/'
    const fetch = mockFetch({ 'DELETE /api/items/5': () => new Response(null, { status: 204 }), '/api/items': [] })

    await api.deleteItem(5)
    await api.items()

    expect(fetch).toHaveBeenCalledTimes(2)
    expect((fetch.mock.calls[0][1]!.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('existing')
    expect((fetch.mock.calls[1][1]!.headers as Record<string, string>)['X-XSRF-TOKEN']).toBeUndefined()
  })

  it('turns ProblemDetail responses into ApiError with field errors', async () => {
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockFetch({
      'POST /api/items': () => json({ detail: 'Validation failed', errors: { amount: 'must be positive' } }, 400),
    })

    const error = await api.createItem({} as never).catch((e) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(400)
    expect(error.message).toBe('Validation failed')
    expect(error.fieldErrors).toEqual({ amount: 'must be positive' })
  })

  it('notifies the unauthorized handler on 401, except for the login call itself', async () => {
    const handler = vi.fn()
    onUnauthorized(handler)
    document.cookie = 'XSRF-TOKEN=t; path=/'
    mockFetch({
      '/api/items': () => json({ detail: 'Unauthorized' }, 401),
      'POST /api/auth/login': () => json({ detail: 'Invalid username or password' }, 401),
    })

    await expect(api.items()).rejects.toThrow('Unauthorized')
    expect(handler).toHaveBeenCalledTimes(1)
    await expect(api.login('a', 'b')).rejects.toThrow('Invalid username or password')
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('passes query parameters for forecast and kind filters', async () => {
    const fetch = mockFetch({ '/api/forecast': {}, '/api/items': [] })
    await api.forecast('2026-12')
    await api.items('SUBSCRIPTION')
    expect(fetch.mock.calls[0][0]).toBe('/api/forecast?month=2026-12')
    expect(fetch.mock.calls[1][0]).toBe('/api/items?kind=SUBSCRIPTION')
  })
})
