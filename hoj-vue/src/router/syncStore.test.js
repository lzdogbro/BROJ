import assert from 'node:assert/strict'
import test from 'node:test'
import { createStore } from 'vuex'
import { createMemoryHistory, createRouter } from 'vue-router'
import { syncRouteStore } from './syncStore.js'

test('detail actions receive route IDs on initial entry, navigation and redirects', async () => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/contest/:contestID', component: {} },
      { path: '/training/:trainingID', component: {} },
      { path: '/group/:groupID', component: {} },
      { path: '/latest', redirect: '/contest/1034' },
      { path: '/blocked', component: {}, beforeEnter: () => false },
    ],
  })
  const store = createStore({
    strict: true,
    actions: {
      detailId: ({ state }, key) => state.route.params[key],
    },
  })
  const stopSync = syncRouteStore(store, router)
  assert.deepEqual(store.state.route.params, {})

  await router.push('/contest/1034')
  assert.equal(await store.dispatch('detailId', 'contestID'), '1034')
  await router.push('/contest/1033')
  assert.equal(await store.dispatch('detailId', 'contestID'), '1033')
  await router.push('/training/7?tab=problems')
  assert.equal(await store.dispatch('detailId', 'trainingID'), '7')
  assert.equal(store.state.route.params.contestID, undefined)
  assert.equal(store.state.route.query.tab, 'problems')
  await router.push('/group/9')
  assert.equal(await store.dispatch('detailId', 'groupID'), '9')
  await router.push('/latest')
  assert.equal(await store.dispatch('detailId', 'contestID'), '1034')
  await router.push('/blocked')
  assert.equal(store.state.route.path, '/contest/1034')
  stopSync()
})
