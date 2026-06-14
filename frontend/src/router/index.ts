import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true, hideShell: true },
  },
  {
    // Agent-first: single page with two columns.
    path: '/',
    name: 'agent',
    component: () => import('@/views/AgentChatView.vue'),
  },
  {
    // Portfolio detail page.
    path: '/portfolio',
    name: 'portfolio',
    component: () => import('@/views/PortfolioView.vue'),
  },
  {
    // Instrument detail page (Robinhood-style).
    path: '/instrument/:instrumentId',
    name: 'instrument',
    component: () => import('@/views/InstrumentView.vue'),
    props: true,
  },
  {
    // News feed page.
    path: '/news',
    name: 'news',
    component: () => import('@/views/NewsView.vue'),
  },
  {
    // News detail page.
    path: '/news/:id',
    name: 'news-detail',
    component: () => import('@/views/NewsDetailView.vue'),
    props: true,
  },
  {
    // Personal settings center.
    path: '/settings',
    name: 'settings',
    component: () => import('@/views/SettingsView.vue'),
  },
  {
    // Legacy routes — redirect to agent view.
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
    meta: { admin: true },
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

export default router
