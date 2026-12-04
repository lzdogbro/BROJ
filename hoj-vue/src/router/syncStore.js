// Keep the route state consumed by contest/training/group actions after the Vue Router 4 migration.
export function syncRouteStore(store, router) {
  const snapshot = ({ name, path, hash, query, params, fullPath, meta }) => ({
    name, path, hash, query: { ...query }, params: { ...params }, fullPath, meta: { ...meta },
  })

  store.registerModule('route', {
    namespaced: true,
    state: () => snapshot(router.currentRoute.value),
    mutations: {
      update(state, route) {
        Object.assign(state, snapshot(route))
      },
    },
  })

  return router.afterEach((to, from, failure) => {
    if (!failure) store.commit('route/update', to)
  })
}
