import { vi } from 'vitest'

type Handler = (init: RequestInit | undefined, url: string) => Response | Promise<Response>

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

/**
 * Stubs global fetch. Routes are matched by "METHOD path" (path without query string) or by plain path for any method.
 * Unmatched requests fail the test loudly.
 */
export function mockFetch(routes: Record<string, Handler | unknown>) {
  const fn = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = input.toString()
    const path = url.split('?')[0]
    const method = init?.method ?? 'GET'
    const route = routes[`${method} ${path}`] ?? routes[`${method} ${url}`] ?? routes[path]
    if (route === undefined) throw new Error(`Unexpected request ${method} ${url}`)
    return typeof route === 'function' ? (route as Handler)(init, url) : json(route)
  })
  vi.stubGlobal('fetch', fn)
  return fn
}
