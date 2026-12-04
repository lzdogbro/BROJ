import { api } from './api'

export function safeDestination(path) {
  return typeof path === 'string' && /^\/(?!\/)/.test(path) && !/[\\\r\n]/.test(path) && !path.startsWith('/auth/') && !path.startsWith('/login') ? path : '/problemset'
}
export async function startCasdoorLogin(destination) {
  const { data } = await api.get('/api/auth/casdoor/dogti/start')
  sessionStorage.setItem('dogti.login', JSON.stringify({ state: data.data.state, destination: safeDestination(destination) }))
  location.assign(data.data.url)
}
export function consumeCasdoorCallback(search, storage = sessionStorage) {
  const pending = JSON.parse(storage.getItem('dogti.login') || 'null')
  storage.removeItem('dogti.login')
  const params = new URLSearchParams(search)
  if (!pending || params.get('state') !== pending.state || params.has('error') || !params.get('code')) throw new Error('登录已过期或与当前浏览器不匹配，请重新登录')
  return { code: params.get('code'), state: pending.state, destination: safeDestination(pending.destination) }
}
