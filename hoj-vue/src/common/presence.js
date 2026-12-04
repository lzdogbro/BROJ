import { reactive } from 'vue'
import api from './api.js'

export const presence = reactive({ statuses: {}, failed: false, preference: null, inPk: false, saving: false })
const subscribers = new Map()
let batchTimer, heartbeatTimer, queued, stopWatch, store
let batchPending = false, heartbeatPending = false, preferenceVersion = 0, generation = 0
// A fresh ID per page runtime, including duplicated tabs; never shared in localStorage.
const connectionId = crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}_${Math.random().toString(36).slice(2)}_page`

export function subscribePresence(uid) {
  if (!uid) return () => {}
  subscribers.set(uid, (subscribers.get(uid) || 0) + 1)
  clearTimeout(queued)
  queued = setTimeout(refreshPresence, 50)
  return () => {
    const count = (subscribers.get(uid) || 1) - 1
    if (count) subscribers.set(uid, count)
    else { subscribers.delete(uid); delete presence.statuses[uid] }
  }
}

export async function refreshPresence() {
  if (document.hidden || batchPending || !subscribers.size) return
  batchPending = true
  const version = preferenceVersion
  try {
    const ids = [...subscribers.keys()]
    for (let i = 0; i < ids.length; i += 100) {
      const { data } = await api.getPresenceBatch(ids.slice(i, i + 100))
      if (version !== preferenceVersion) { setTimeout(refreshPresence, 0); return }
      for (const [uid, status] of Object.entries(data.data)) {
        if (subscribers.has(uid)) presence.statuses[uid] = status
      }
    }
    presence.failed = false
  } catch { presence.failed = true }
  finally { batchPending = false }
}

async function heartbeat() {
  if (!store?.getters.isAuthenticated || heartbeatPending) return
  heartbeatPending = true
  const version = preferenceVersion, session = generation
  try {
    const { data } = await api.presenceHeartbeat(connectionId)
    if (session === generation && version === preferenceVersion && !presence.saving) {
      presence.preference = data.data.preference
      presence.inPk = data.data.inPk
    }
  } catch { /* Background failures must not create repeated toast notifications. */ }
  finally {
    heartbeatPending = false
    if (session !== generation && store?.getters.isAuthenticated) heartbeat()
  }
}

export async function setPresencePreference(value) {
  if (presence.saving) return
  presence.saving = true
  preferenceVersion++
  const session = generation
  try {
    const { data } = await api.setPresencePreference(value)
    if (session === generation) {
      presence.preference = data.data.preference
      presence.inPk = data.data.inPk
      const uid = store?.getters.userInfo?.uid
      if (uid) presence.statuses[uid] = data.data.status
    }
    await refreshPresence()
  } finally { presence.saving = false }
}

function wake() {
  if (!document.hidden) { heartbeat(); refreshPresence() }
}

export function startPresence(appStore) {
  stopPresence()
  store = appStore
  stopWatch = store.watch(() => `${store.getters.isAuthenticated}:${store.getters.userInfo?.uid || ''}`, () => {
    generation++
    presence.preference = null
    presence.inPk = false
    heartbeat()
  }, { immediate: true })
  heartbeatTimer = setInterval(heartbeat, 30000)
  batchTimer = setInterval(refreshPresence, 15000)
  document.addEventListener('visibilitychange', wake)
  window.addEventListener('online', wake)
  window.addEventListener('focus', wake)
}

export function stopPresence() {
  generation++
  stopWatch?.()
  stopWatch = null
  clearInterval(heartbeatTimer)
  clearInterval(batchTimer)
  clearTimeout(queued)
  document.removeEventListener('visibilitychange', wake)
  window.removeEventListener('online', wake)
  window.removeEventListener('focus', wake)
  store = null
}
