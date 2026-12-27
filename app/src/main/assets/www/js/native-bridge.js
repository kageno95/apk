(function () {
  if (!window.ShadowNative || typeof window.ShadowNative.apiCall !== 'function') return

  const origFetch = window.fetch.bind(window)
  const pending = new Map()
  let nextId = 1

  window.__shadowResolve = function (id, status, body) {
    const entry = pending.get(String(id))
    if (!entry) return
    pending.delete(String(id))
    const headers = new Headers({ 'Content-Type': 'application/json; charset=utf-8' })
    entry.resolve(new Response(body || '{}', { status: Number(status) || 200, headers }))
  }

  window.fetch = function (input, init) {
    const rawUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '')
    let isApi = false
    let pathWithQuery = rawUrl

    if (rawUrl.startsWith('/api/')) {
      isApi = true
    } else if (rawUrl.startsWith('https://appassets.shadowtools.local/api/')) {
      isApi = true
      pathWithQuery = rawUrl.replace('https://appassets.shadowtools.local', '')
    }

    if (!isApi || pathWithQuery.startsWith('/api/proxy')) {
      return origFetch(input, init)
    }

    const method = ((init && init.method) || (input && input.method) || 'GET').toUpperCase()
    const body = init && typeof init.body === 'string' ? init.body : ''
    const id = String(nextId++)

    return new Promise((resolve) => {
      pending.set(id, { resolve })
      try {
        window.ShadowNative.apiCall(id, method, pathWithQuery, body)
      } catch (err) {
        pending.delete(id)
        resolve(
          new Response(JSON.stringify({ ok: false, error: err?.message || 'Native API error' }), {
            status: 500,
            headers: { 'Content-Type': 'application/json; charset=utf-8' },
          })
        )
      }
    })
  }
})()
