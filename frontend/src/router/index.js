import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'

const routes = [
  { path: '/login', component: () => import('../views/LoginView.vue') },
  {
    path: '/',
    component: () => import('../layout/AdminLayout.vue'),
    children: [
      { path: '', redirect: '/dashboard' },
      { path: 'dashboard', component: () => import('../views/DashboardView.vue') },
      { path: 'overview', component: () => import('../views/OverviewView.vue') },
      { path: 'profile', component: () => import('../views/ProfileView.vue') },
      { path: 'users', component: () => import('../views/UserListView.vue') },
      { path: 'elder-users', component: () => import('../views/ElderUserReviewView.vue') },
      { path: 'elder-users/archive', component: () => import('../views/ElderUserArchiveView.vue') },
      { path: 'departments', component: () => import('../views/DepartmentView.vue') },
      { path: 'positions', component: () => import('../views/PositionView.vue') },
      { path: 'menus', component: () => import('../views/MenuConfigView.vue') },
      { path: 'banners', component: () => import('../views/BannerView.vue') },
      { path: 'venues', redirect: (to) => ({ path: '/venues/rooms', query: to.query }) },
      { path: 'venues/rooms', component: () => import('../views/VenueRoomsView.vue') },
      { path: 'venues/equipment', component: () => import('../views/VenueEquipmentCatalogView.vue') },
      { path: 'venues/blocks', component: () => import('../views/VenueBlocksView.vue') },
      { path: 'activity-schedules', redirect: '/activity-schedules/workspace' },
      { path: 'activity-schedules/workspace', component: () => import('../views/ActivityScheduleView.vue') },
      { path: 'activity-schedules/templates', component: () => import('../views/ActivityScheduleView.vue') },
      { path: 'activity-schedules/recurring', component: () => import('../views/ActivityScheduleView.vue') },
      { path: 'identity-checkin-acceptance', component: () => import('../views/IdentityCheckInAcceptanceView.vue') },
      { path: 'reservations', component: () => import('../views/ReservationView.vue') },
      { path: 'certificates', component: () => import('../views/CertificateView.vue') },
      { path: 'notifications', component: () => import('../views/NotificationView.vue') },
      { path: 'big-screen', component: () => import('../views/BigScreenView.vue') },
      { path: 'logs', component: () => import('../views/LogView.vue') },
      { path: 'reports', component: () => import('../views/ReportView.vue') },
      { path: 'dictionaries', component: () => import('../views/DictionaryView.vue') },
      { path: 'reservation-rules', component: () => import('../views/ReservationRuleView.vue') },
      { path: 'certificate-rules', component: () => import('../views/CertificateRuleView.vue') },
      { path: 'login-logs', component: () => import('../views/LoginLogView.vue') }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.path !== '/login' && !auth.isLogin) {
    return {
      path: '/login',
      query: to.fullPath && to.fullPath !== '/' ? { redirect: to.fullPath } : undefined
    }
  }
  if (to.path === '/login' && auth.isLogin) {
    return '/dashboard'
  }
  if (auth.isLogin && !auth.user) {
    try {
      await auth.fetchMe()
    } catch (_) {
      auth.clearLocal()
      return '/login'
    }
  }
})

export default router
