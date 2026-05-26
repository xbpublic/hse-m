<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Bell,
  Calendar,
  DataAnalysis,
  Expand,
  Fold,
  Grid,
  Message,
  Monitor,
  Moon,
  Odometer,
  OfficeBuilding,
  Setting,
  Sunny,
  SwitchButton,
  UserFilled
} from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const collapsed = ref(localStorage.getItem('oa-sidebar-collapsed') === '1')
const darkMode = ref(localStorage.getItem('oa-theme') === 'dark')
const nowText = ref('')
let clockTimer = null

const rolesAll = ['ADMIN', 'AUDITOR', 'OPERATOR']

const menuGroups = [
  { path: '/dashboard', label: '工作台', icon: Odometer, roles: rolesAll },
  { path: '/overview', label: '总览', icon: Grid, roles: rolesAll },
  {
    label: '活动与预约',
    icon: Calendar,
    roles: rolesAll,
    children: [
      { path: '/activity-schedules/workspace', label: '排课工作台', roles: rolesAll },
      { path: '/activity-schedules/templates', label: '课程表管理', roles: rolesAll },
      { path: '/activity-schedules/recurring', label: '新增长期课程', roles: rolesAll },
      { path: '/reservations', label: '预约审核', roles: rolesAll },
      { path: '/reservation-rules', label: '预约规则', roles: rolesAll }
    ]
  },
  {
    label: '用户管理',
    icon: UserFilled,
    roles: ['ADMIN'],
    children: [
      { path: '/elder-users', label: '注册审核', roles: ['ADMIN'] },
      { path: '/elder-users/archive', label: '档案列表', roles: ['ADMIN'] }
    ]
  },
  {
    label: '场地资源',
    icon: OfficeBuilding,
    roles: rolesAll,
    children: [
      { path: '/venues/rooms', label: '楼栋与房间', roles: rolesAll },
      { path: '/venues/equipment', label: '设备目录', roles: rolesAll },
      { path: '/venues/blocks', label: '封场管理', roles: rolesAll }
    ]
  },
  { path: '/reports', label: '数据报表', icon: DataAnalysis, roles: rolesAll },
  {
    label: '内容发布',
    icon: Bell,
    roles: rolesAll,
    children: [
      { path: '/notifications', label: '通知消息', roles: rolesAll },
      { path: '/banners', label: 'Banner 宣传', roles: rolesAll }
    ]
  },
  { path: '/big-screen', label: '大屏展示', icon: Monitor, roles: ['ADMIN', 'OPERATOR'] }
]

const roleCode = computed(() => authStore.roleCode || 'ADMIN')
const allowByRole = (item) => !item.roles?.length || item.roles.includes(roleCode.value)

const visibleMenus = computed(() => menuGroups
  .filter(allowByRole)
  .map((item) => ({
    ...item,
    children: item.children?.filter(allowByRole)
  }))
  .filter((item) => item.path || item.children?.length))

const flatMenus = computed(() => {
  const list = []
  visibleMenus.value.forEach((item) => {
    if (item.path) list.push(item)
    item.children?.forEach((child) => list.push(child))
  })
  return list
})

const pageTitle = computed(() => flatMenus.value.find((item) => item.path === route.path)?.label || '管理后台')
const activePath = computed(() => flatMenus.value.find((item) => item.path === route.path)?.path || route.path)

function toggleCollapsed() {
  collapsed.value = !collapsed.value
  localStorage.setItem('oa-sidebar-collapsed', collapsed.value ? '1' : '0')
}

function applyTheme() {
  document.documentElement.classList.toggle('oa-dark', darkMode.value)
  localStorage.setItem('oa-theme', darkMode.value ? 'dark' : 'light')
}

watch(darkMode, applyTheme)

function updateClock() {
  const formatter = new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    weekday: 'short',
    hour12: false
  })
  nowText.value = formatter.format(new Date())
}

function handleMenuSelect(path) {
  if (path && path !== route.path) router.push(path)
}

async function logout() {
  await authStore.logout()
  ElMessage.success('已退出登录')
  router.push('/login')
}

onMounted(() => {
  applyTheme()
  updateClock()
  clockTimer = window.setInterval(updateClock, 30000)
})

onUnmounted(() => {
  if (clockTimer) window.clearInterval(clockTimer)
})
</script>

<template>
  <div class="admin-shell" :class="{ 'is-collapsed': collapsed }">
    <aside class="admin-sidebar">
      <div class="brand-area">
        <div class="brand-mark" aria-hidden="true">
          <span class="mark-orbit" />
          <span class="mark-core" />
          <span class="mark-stem" />
        </div>
        <div class="brand-copy">
          <strong>老干部活动中心</strong>
          <span>管理系统</span>
        </div>
      </div>

      <el-menu
        class="admin-menu"
        :collapse="collapsed"
        :default-active="activePath"
        background-color="transparent"
        text-color="#4b5563"
        active-text-color="#ffffff"
        @select="handleMenuSelect"
      >
        <template v-for="item in visibleMenus" :key="item.path || item.label">
          <el-menu-item v-if="item.path" :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <template #title>{{ item.label }}</template>
          </el-menu-item>

          <el-sub-menu v-else :index="item.label">
            <template #title>
              <el-icon><component :is="item.icon" /></el-icon>
              <span>{{ item.label }}</span>
            </template>
            <el-menu-item v-for="child in item.children" :key="child.path" :index="child.path">
              <span class="submenu-dot" />
              <template #title>{{ child.label }}</template>
            </el-menu-item>
          </el-sub-menu>
        </template>
      </el-menu>

      <button class="sidebar-toggle" type="button" :title="collapsed ? '展开侧边栏' : '收起侧边栏'" @click="toggleCollapsed">
        <el-icon><component :is="collapsed ? Expand : Fold" /></el-icon>
      </button>

      <div class="sidebar-status">
        <span />
        <div>
          <strong>系统运行正常</strong>
          <p>今日运营入口</p>
        </div>
      </div>
    </aside>

    <main class="admin-main">
      <header class="admin-topbar">
        <div class="topbar-title">
          <h1>{{ pageTitle }}</h1>
        </div>

        <div class="topbar-actions">
          <div class="time-chip">{{ nowText }}</div>
          <button class="tool-chip" type="button" :title="darkMode ? '切换明亮主题' : '切换暗色主题'" @click="darkMode = !darkMode">
            <el-icon><component :is="darkMode ? Moon : Sunny" /></el-icon>
            <span>主题</span>
          </button>
          <button class="tool-chip" type="button" title="系统设置">
            <el-icon><Setting /></el-icon>
            <span>设置</span>
          </button>
          <button class="tool-chip" type="button" title="消息">
            <el-icon><Message /></el-icon>
            <span>消息</span>
          </button>
          <div class="user-chip">
            <span class="user-avatar" aria-hidden="true">
              <i />
            </span>
            <div>
              <strong>{{ authStore.displayName }}</strong>
              <p>{{ roleCode }}</p>
            </div>
          </div>
          <button class="logout-btn" type="button" title="退出登录" @click="logout">
            <el-icon><SwitchButton /></el-icon>
          </button>
        </div>
      </header>

      <section class="admin-workspace" :class="{ 'is-overview-workspace': route.path === '/overview' }">
        <router-view />
      </section>
    </main>
  </div>
</template>

<style scoped>
.admin-shell {
  height: 100vh;
  min-height: 0;
  display: grid;
  grid-template-columns: 252px minmax(0, 1fr);
  column-gap: 20px;
  padding: 22px 24px;
  font-size: 15px;
  background:
    radial-gradient(circle at 86% -10%, rgba(34, 199, 184, .16), transparent 28%),
    linear-gradient(120deg, #fbfcfd 0%, #f3f6f8 58%, #e9eef2 100%);
  color: #111827;
  transition: grid-template-columns .24s ease;
}

.admin-shell.is-collapsed {
  grid-template-columns: 84px minmax(0, 1fr);
}

.admin-sidebar,
.admin-topbar,
.admin-workspace {
  border: 1px solid rgba(255, 255, 255, .9);
  background: rgba(255, 255, 255, .72);
  box-shadow: 0 18px 46px rgba(15, 23, 42, .06);
  backdrop-filter: blur(22px);
}

.admin-sidebar {
  position: relative;
  height: 100%;
  min-height: 0;
  border-radius: 24px;
  padding: 18px 14px;
  overflow: hidden;
}

.brand-area {
  height: 58px;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 6px 14px;
  border-bottom: 1px solid #e5eaf0;
}

.brand-mark {
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  border-radius: 14px;
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(circle at 72% 22%, rgba(201, 169, 110, .38), transparent 26%),
    linear-gradient(145deg, #0c1e35 0%, #142b42 58%, #081421 100%);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, .16),
    0 12px 24px rgba(12, 30, 53, .18);
}

.brand-mark::before,
.brand-mark::after,
.user-avatar::before,
.user-avatar::after {
  content: '';
  position: absolute;
  pointer-events: none;
}

.brand-mark::before,
.user-avatar::before {
  left: 11px;
  top: 13px;
  width: 21px;
  height: 12px;
  border: 2px solid rgba(201, 169, 110, .92);
  border-top-color: transparent;
  border-radius: 50%;
  transform: rotate(-15deg);
}

.brand-mark::after,
.user-avatar::after {
  left: 12px;
  right: 12px;
  bottom: 11px;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(232, 228, 223, .76), transparent);
}

.mark-core,
.user-avatar i {
  position: absolute;
  left: 18px;
  top: 11px;
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: #e8e4df;
  box-shadow: 0 0 0 4px rgba(232, 228, 223, .08);
}

.mark-stem {
  position: absolute;
  left: 20px;
  top: 18px;
  width: 3px;
  height: 14px;
  border-radius: 999px;
  background: linear-gradient(180deg, #e8e4df, rgba(201, 169, 110, .82));
}

.mark-orbit {
  position: absolute;
  left: 7px;
  top: 7px;
  width: 28px;
  height: 28px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, .13);
}

.brand-copy {
  min-width: 0;
  display: grid;
  gap: 2px;
  transition: opacity .2s ease;
}

.brand-copy strong {
  font-family: var(--oa-font-serif);
  font-size: 16px;
  font-weight: 700;
  letter-spacing: .01em;
  white-space: nowrap;
}

.brand-copy span {
  color: #64748b;
  font-size: 13px;
  font-weight: 550;
}

.is-collapsed .brand-copy {
  opacity: 0;
  pointer-events: none;
}

.admin-menu {
  border: none;
  margin-top: 14px;
}

.admin-menu:not(.el-menu--collapse) {
  width: 100%;
}

:deep(.admin-menu .el-menu-item),
:deep(.admin-menu .el-sub-menu__title) {
  height: 48px;
  margin: 4px 0;
  border-radius: 15px;
  font-size: 15px;
  font-weight: 700;
}

:deep(.admin-menu .el-menu-item.is-active) {
  background: linear-gradient(135deg, #111827 0%, #1f2937 100%);
  box-shadow: 0 10px 20px rgba(15, 23, 42, .15);
}

:deep(.admin-menu .el-sub-menu .el-menu-item) {
  height: 38px;
  padding-left: 40px !important;
  color: #64748b;
  font-size: 14px;
  font-weight: 700;
}

:deep(.admin-menu .el-sub-menu .el-menu-item.is-active) {
  color: #0f766e;
  background: rgba(204, 251, 241, .45);
  box-shadow: none;
}

.submenu-dot {
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: currentColor;
  margin-right: 10px;
}

.sidebar-toggle {
  position: absolute;
  right: -1px;
  top: 44%;
  width: 30px;
  height: 52px;
  border: 1px solid #e2e8f0;
  border-right: none;
  border-radius: 16px 0 0 16px;
  background: rgba(255, 255, 255, .94);
  color: #64748b;
  cursor: pointer;
}

.sidebar-status {
  position: absolute;
  left: 18px;
  right: 18px;
  bottom: 18px;
  min-height: 62px;
  border-radius: 16px;
  border: 1px solid #e2e8f0;
  background: rgba(246, 248, 250, .92);
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  transition: opacity .2s ease;
}

.sidebar-status > span {
  width: 9px;
  height: 9px;
  border-radius: 999px;
  background: #22c7b8;
  box-shadow: 0 0 0 5px rgba(34, 199, 184, .16);
}

.sidebar-status strong {
  font-size: 14px;
  line-height: 19px;
}

.sidebar-status p {
  margin: 3px 0 0;
  color: #64748b;
  font-size: 13px;
  line-height: 18px;
}

.is-collapsed .sidebar-status {
  opacity: 0;
  pointer-events: none;
}

.admin-main {
  min-width: 0;
  min-height: 0;
  display: grid;
  grid-template-rows: 64px minmax(0, 1fr);
  gap: 16px;
}

.admin-topbar {
  border-radius: 22px;
  padding: 0 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
}

.topbar-title h1 {
  margin: 0;
  font-family: var(--oa-font-serif);
  font-size: 23px;
  font-weight: 700;
  line-height: 1.1;
  letter-spacing: .01em;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.time-chip,
.tool-chip,
.user-chip,
.logout-btn {
  height: 34px;
  border: 1px solid #e2e8f0;
  background: rgba(255, 255, 255, .74);
  border-radius: 17px;
  display: inline-flex;
  align-items: center;
  color: #475569;
}

.time-chip {
  padding: 0 14px;
  min-width: 112px;
  justify-content: center;
  font-family: var(--oa-font-number);
  font-size: 14px;
  font-weight: 700;
}

.tool-chip {
  gap: 5px;
  padding: 0 13px;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.user-chip {
  height: 40px;
  border-radius: 20px;
  padding: 0 11px 0 4px;
  gap: 8px;
}

.user-avatar {
  width: 32px;
  height: 32px;
  border-radius: 16px;
  position: relative;
  display: block;
  overflow: hidden;
  background:
    radial-gradient(circle at 72% 22%, rgba(201, 169, 110, .38), transparent 26%),
    linear-gradient(145deg, #0c1e35 0%, #142b42 62%, #081421 100%);
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, .16);
}

.user-avatar::before {
  left: 7px;
  top: 10px;
  width: 18px;
  height: 10px;
}

.user-avatar::after {
  left: 8px;
  right: 8px;
  bottom: 9px;
}

.user-avatar i {
  left: 13px;
  top: 9px;
  width: 5px;
  height: 5px;
}

.user-chip strong,
.user-chip p {
  display: block;
  max-width: 88px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.user-chip strong {
  font-size: 14px;
  font-weight: 700;
}

.user-chip p {
  margin: 2px 0 0;
  color: #94a3b8;
  font-size: 12px;
  font-weight: 650;
}

.logout-btn {
  width: 36px;
  justify-content: center;
  font-size: 14px;
  cursor: pointer;
}

.admin-workspace {
  min-width: 0;
  min-height: 0;
  border-radius: 24px;
  padding: 22px;
  overflow: auto;
}

.admin-workspace.is-overview-workspace {
  overflow: hidden;
}

@media (max-width: 1180px) {
  .admin-shell {
    padding: 16px;
    grid-template-columns: 84px minmax(0, 1fr);
    column-gap: 14px;
  }

  .admin-sidebar {
    height: 100%;
  }

  .brand-copy,
  .sidebar-status {
    display: none;
  }

  .topbar-actions .tool-chip span,
  .time-chip {
    display: none;
  }
}
</style>
