import test, { mock } from 'node:test'
import assert from 'node:assert/strict'
import { createStore } from 'vuex'

const ok = data => Promise.resolve({ data: { data } })
let batchCalls = [], heartbeatCalls = 0
let batchImpl = uids => ok(Object.fromEntries(uids.map(uid => [uid, 'online'])))
let heartbeatImpl = () => ok({ preference: 'online', inPk: false })
await mock.module('./api.js', { defaultExport: {
  getPresenceBatch: uids => { batchCalls.push(uids); return batchImpl(uids) },
  presenceHeartbeat: () => { heartbeatCalls++; return heartbeatImpl() },
  setPresencePreference: preference => ok({ preference, status: preference === 'invisible' ? 'offline' : 'online', inPk: false }),
} })
globalThis.document = Object.assign(new EventTarget(), { hidden: false })
globalThis.window = new EventTarget()
const { presence, subscribePresence, refreshPresence, startPresence, stopPresence, setPresencePreference } = await import('./presence.js')
const flush = () => new Promise(resolve => setImmediate(resolve))

function makeStore() {
  return createStore({
    state: { token: 'session', uid: 'me' },
    getters: { isAuthenticated: s => !!s.token, userInfo: s => ({ uid: s.uid }) },
    mutations: { token: (s, token) => { s.token = token } },
  })
}

test('presence subscriptions batch, pause and recover without inventing offline', async () => {
  const releases = Array.from({ length: 101 }, (_, i) => subscribePresence(`u${i}`))
  const duplicate = subscribePresence('u0')
  try {
    await refreshPresence()
    assert.deepEqual(batchCalls.map(ids => ids.length), [100, 1])
    releases[0]()
    assert.equal(presence.statuses.u0, 'online', 'another subscriber still uses this user')
    document.hidden = true
    await refreshPresence()
    assert.equal(batchCalls.length, 2)
    document.hidden = false
    batchImpl = () => Promise.reject(new Error('network unavailable'))
    await refreshPresence()
    assert.equal(presence.failed, true)
    assert.equal(presence.statuses.u0, 'online', 'retain last known status on network errors')
    batchImpl = ids => ok(Object.fromEntries(ids.map(uid => [uid, 'offline'])))
    await refreshPresence()
    assert.equal(presence.failed, false)
    assert.equal(presence.statuses.u0, 'offline')
  } finally { releases.slice(1).forEach(fn => fn()); duplicate(); stopPresence() }
})

test('late heartbeat cannot undo a newly saved invisible preference', async () => {
  let resolveHeartbeat
  heartbeatImpl = () => new Promise(resolve => { resolveHeartbeat = resolve })
  startPresence(makeStore())
  try {
    await setPresencePreference('invisible')
    resolveHeartbeat({ data: { data: { preference: 'online', inPk: false } } })
    await flush()
    assert.equal(presence.preference, 'invisible')
  } finally { stopPresence() }
})

test('token refresh retains preference, while logout stops future heartbeats', async () => {
  heartbeatImpl = () => ok({ preference: 'invisible', inPk: true })
  const store = makeStore()
  startPresence(store)
  try {
    await flush()
    store.commit('token', 'refreshed-session')
    await flush()
    assert.equal(presence.preference, 'invisible')
    store.commit('token', '')
    await flush()
    const count = heartbeatCalls
    window.dispatchEvent(new Event('focus'))
    await flush()
    assert.equal(heartbeatCalls, count)
    assert.equal(presence.preference, null)
  } finally { stopPresence() }
})

test('unsubscribed users are not restored by an old batch response', async () => {
  let resolveBatch
  batchImpl = () => new Promise(resolve => { resolveBatch = resolve })
  const release = subscribePresence('gone')
  const request = refreshPresence()
  release()
  resolveBatch({ data: { data: { gone: 'online' } } })
  await request
  assert.equal(presence.statuses.gone, undefined)
  stopPresence()
})
