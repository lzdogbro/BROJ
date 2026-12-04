import axios from 'axios'

// 主站的登录/注册/找回密码全部由 OJ 后端代理，浏览器不跳转认证中心
// （见 components/oj/common/AuthGateway.vue）。下面这个回调解析只服务于仍走
// OAuth 重定向的外部客户端，主站前端目前不发起该流程。

export async function getCasdoorConfig() {
  const { data } = await axios.get('/api/auth/casdoor/config')
  return data.data
}

export function consumeCasdoorCallback(search, storage = sessionStorage) {
  const pending = JSON.parse(storage.getItem('casdoor.login') || 'null')
  storage.removeItem('casdoor.login')
  const params = new URLSearchParams(search)
  if (!pending || params.get('state') !== pending.state || params.has('error') || !params.get('code')) {
    throw new Error('登录请求已过期、被取消或与当前浏览器不匹配，请重新登录。')
  }
  const destination = typeof pending.destination === 'string' && /^\/(?!\/)/.test(pending.destination)
    && !/[\\\r\n]/.test(pending.destination) && !pending.destination.startsWith('/auth/callback')
    ? pending.destination : '/home'
  return { code: params.get('code'), state: pending.state, destination }
}
