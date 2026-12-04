import { createApp } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import App from './App.vue'
import { session, refreshUser, canTeach, canAdmin } from './api'
import './style.css'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/problemset' },
    { path: '/login', component: () => import('./views/Login.vue'), meta: { public: true } },
    { path: '/auth/callback', component: () => import('./views/Login.vue'), meta: { public: true } },
    { path: '/problemset', component: () => import('./views/Questions.vue') },
    { path: '/manage/questions', component: () => import('./views/Questions.vue'), meta: { teacher: true } },
    { path: '/sets', component: () => import('./views/Sets.vue') },
    { path: '/manage/sets', component: () => import('./views/Sets.vue'), meta: { teacher: true } },
    { path: '/attempts', component: () => import('./views/Records.vue') },
    { path: '/mistakes', component: () => import('./views/Records.vue') },
    { path: '/review', component: () => import('./views/Records.vue'), meta: { teacher: true } },
    { path: '/attempts/:id', component: () => import('./views/Attempt.vue') },
    { path: '/users', component: () => import('./views/Users.vue'), meta: { admin: true } },
    { path: '/settings', component: () => import('./views/Settings.vue'), meta: { root: true } },
    { path: '/:pathMatch(.*)*', redirect: '/problemset' },
  ],
})
router.beforeEach(async to => {
  if (!session.ready) await refreshUser()
  if (!to.meta.public && !session.user) return { path: '/login', query: { next: to.fullPath } }
  if ((to.meta.teacher && !canTeach()) || (to.meta.admin && !canAdmin()) || (to.meta.root && session.user?.role !== 'SUPER_ADMIN')) return '/problemset'
})
createApp(App).use(router).use(ElementPlus).mount('#app')
