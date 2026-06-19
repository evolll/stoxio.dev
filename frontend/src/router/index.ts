import {createRouter, createWebHistory, type RouteRecordRaw} from 'vue-router'
import {useAuthStore} from '@/stores/auth'
import i18n from '@/i18n'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true, hideShell: true, titleKey: 'route.login' },
  },
  {
    // Agent-first: single page with two columns.
    path: '/',
    name: 'agent',
    component: () => import('@/views/AgentChatView.vue'),
    meta: { titleKey: 'route.agent' },
  },
  {
    // Portfolio detail page.
    path: '/portfolio',
    name: 'portfolio',
    component: () => import('@/views/PortfolioView.vue'),
    meta: { titleKey: 'route.portfolio' },
  },
  {
    // Instrument detail page (Robinhood-style).
    path: '/instrument/:instrumentId',
    name: 'instrument',
    component: () => import('@/views/InstrumentView.vue'),
    props: true,
    meta: { titleKey: 'route.instrument' },
  },
  {
    // Board detail page (trend + member stocks).
    path: '/board/:boardId',
    name: 'board',
    component: () => import('@/views/BoardDetailView.vue'),
    props: true,
    meta: { titleKey: 'route.board' },
  },
  {
    // News feed page.
    path: '/news',
    name: 'news',
    component: () => import('@/views/NewsView.vue'),
    meta: { titleKey: 'route.news' },
  },
  {
    // News detail page.
    path: '/news/:id',
    name: 'news-detail',
    component: () => import('@/views/NewsDetailView.vue'),
    props: true,
    meta: { titleKey: 'route.newsDetail' },
  },
  {
    // Personal settings center.
    path: '/settings',
    name: 'settings',
    component: () => import('@/views/SettingsView.vue'),
    meta: { titleKey: 'route.settings' },
  },
  {
    // Legacy routes - redirect to agent view.
    path: '/dashboard',
    redirect: '/',
  },
  {
    path: '/market',
    redirect: '/',
  },
  {
    path: '/chat',
    redirect: '/',
  },
  {
    // Admin backoffice: sidebar shell, gated to ADMIN role.
    path: '/admin',
    component: () => import('@/views/admin/AdminLayout.vue'),
    meta: { admin: true, titleKey: 'route.admin' },
    children: [
      { path: '', redirect: { name: 'admin-overview' } },
      {
        path: 'overview',
        name: 'admin-overview',
        component: () => import('@/views/admin/OverviewView.vue'),
      },
      {
        path: 'users',
        name: 'admin-users',
        component: () => import('@/views/admin/UsersView.vue'),
      },
      {
        path: 'config',
        name: 'admin-config',
        component: () => import('@/views/admin/ConfigView.vue'),
      },
      {
        path: 'collection',
        name: 'admin-collection',
        component: () => import('@/views/admin/CollectionView.vue'),
      },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (!to.meta.public && !auth.isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && auth.isAuthenticated) {
    return { name: 'agent' }
  }
  if (to.matched.some((r) => r.meta.admin) && !auth.isAdmin) {
    return { name: 'agent' }
  }
  return true
})

// Set the document title per route. The titleKey is an i18n key resolved against the active locale;
// the nearest matched route with a titleKey wins (so admin children inherit the admin title), and
// the app name is always the suffix. Falls back to the bare app name when no key is present.
router.afterEach((to) => {
  const appName = 'Stoxio'
  const matched = [...to.matched].reverse().find((r) => r.meta.titleKey)
  const key = matched?.meta.titleKey as string | undefined
  document.title = key ? `${i18n.global.t(key)} · ${appName}` : appName
})

export default router
