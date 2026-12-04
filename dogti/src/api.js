import axios from 'axios'
import { reactive } from 'vue'
import { ElMessage } from 'element-plus'

export const session = reactive({ user: null, ready: false })
export const api = axios.create({ timeout: 30000 })
export function clearSession() { localStorage.removeItem('dogti.token'); session.user = null }
api.interceptors.request.use(config => {
  const token = localStorage.getItem('dogti.token')
  if (token && !config.url.startsWith('/api/auth/') && config.url !== '/api/login') config.headers.Authorization = token
  config.headers['Url-Type'] = 'general'
  return config
})
api.interceptors.response.use(response => {
  if (response.headers['refresh-token'] && response.headers.authorization) localStorage.setItem('dogti.token', response.headers.authorization)
  if (response.data.status && response.data.status !== 200) {
    if (response.data.status === 401) clearSession()
    const error = new Error(response.data.msg || '请求失败')
    error.status = response.data.status
    throw error
  }
  return response
}, error => {
  if (error.response?.status === 401) clearSession()
  throw new Error(error.response?.data?.msg || '连接失败，请稍后重试')
})
export async function request(method, url, data, params) { return (await api({method, url: '/api/ti' + url, data, params})).data.data }
export async function refreshUser() {
  try { session.user = localStorage.getItem('dogti.token') ? await request('get','/me') : null }
  catch { clearSession() }
  finally { session.ready = true }
}
export async function acceptLogin(response) {
  if (!response.headers.authorization) throw new Error('登录未返回有效凭证')
  localStorage.setItem('dogti.token',response.headers.authorization)
  await refreshUser()
  if (!session.user) throw new Error('此账号无法访问鲸小有题')
}
export function notify(error) { ElMessage.error(error.message || '操作失败') }
export const types = { SINGLE: '单选题', MULTIPLE: '多选题', JUDGE: '判断题', BLANK: '填空题', SHORT_ANSWER: '简答题' }
export const roles = { USER: '普通用户', TEACHER: '教师', ADMIN: '管理员', SUPER_ADMIN: '超级管理员' }
export const kinds = { LIST: '题单', PRACTICE: '练习', EXAM: '考试' }
export const statuses = { DRAFT: '答题中', PENDING: '待批改', GRADED: '已批改' }
export const canTeach = () => ['TEACHER','ADMIN','SUPER_ADMIN'].includes(session.user?.role)
export const canAdmin = () => ['ADMIN','SUPER_ADMIN'].includes(session.user?.role)
export const formatTime = v => v ? new Date(v).toLocaleString('zh-CN', {hour12:false}) : '不限'
