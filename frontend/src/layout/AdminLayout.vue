<script setup>
import { computed, onMounted, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import http from '../api/http'
import {
  DataAnalysis,
  Bell,
  CollectionTag,
  Calendar,
  Document,
  DocumentCopy,
  OfficeBuilding,
  Odometer,
  Setting,
  Tickets,
  Connection,
  Histogram,
  User,
  UserFilled
} from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const remoteMenus = reactive({ list: [] })

const baseMenuMap = {
  '/dashboard': { path: '/dashboard', label: '总览驾驶舱', icon: Odometer, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 1 },
  '/profile': { path: '/profile', label: '个人中心', icon: UserFilled, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 2 },
  '/users': { path: '/users', label: '用户与权限', icon: User, roles: ['ADMIN', 'AUDITOR'], sortNo: 3 },
  '/elder-users': { path: '/elder-users', label: '老干部审核', icon: UserFilled, roles: ['ADMIN'], sortNo: 4 },
  '/departments': { path: '/departments', label: '部门管理', icon: OfficeBuilding, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 5 },
  '/positions': { path: '/positions', label: '岗位管理', icon: User, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 6 },
  '/menus': { path: '/menus', label: '菜单管理', icon: Setting, roles: ['ADMIN'], sortNo: 6 },
  '/banners': { path: '/banners', label: 'Banner管理', icon: Bell, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 7 },
  '/venues': { path: '/venues', label: '场地管理', icon: OfficeBuilding, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 8 },
  '/identity-checkin-acceptance': { path: '/identity-checkin-acceptance', label: '身份码验收', icon: Connection, roles: ['ADMIN', 'OPERATOR'], sortNo: 9 },
  '/reservations': { path: '/reservations', label: '预约审核', icon: Calendar, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 9 },
  '/certificates': { path: '/certificates', label: '证件办理', icon: Tickets, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 10 },
  '/notifications': { path: '/notifications', label: '消息中心', icon: Bell, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 11 },
  '/logs': { path: '/logs', label: '操作日志', icon: Document, roles: ['ADMIN', 'AUDITOR'], sortNo: 12 },
  '/login-logs': { path: '/login-logs', label: '登录日志', icon: Histogram, roles: ['ADMIN', 'AUDITOR'], sortNo: 13 },
  '/dictionaries': { path: '/dictionaries', label: '数据字典', icon: CollectionTag, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 14 },
  '/reservation-rules': { path: '/reservation-rules', label: '预约规则', icon: DocumentCopy, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 15 },
  '/certificate-rules': { path: '/certificate-rules', label: '证件规则', icon: Tickets, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 16 },
  '/reports': { path: '/reports', label: '统计报表', icon: DataAnalysis, roles: ['ADMIN', 'AUDITOR', 'OPERATOR'], sortNo: 17 }
}

const menus = computed(() => {
  const source = remoteMenus.list.length
    ? remoteMenus.list.map((item) => {
        const fallback = baseMenuMap[item.path] || {}
        return {
          ...fallback,
          path: item.path,
          label: item.name || fallback.label || item.path,
          roles: item.requiredRoles ? item.requiredRoles.split(',').map((v) => v.trim()).filter(Boolean) : (fallback.roles || []),
          sortNo: item.sortNo ?? fallback.sortNo ?? 999,
          visible: item.visible ?? 1,
          icon: fallback.icon || Setting
        }
      })
    : Object.values(baseMenuMap)
  if (remoteMenus.list.length && !source.some((item) => item.path === '/identity-checkin-acceptance')) {
    source.push(baseMenuMap['/identity-checkin-acceptance'])
  }
  return source
    .filter((item) => item.visible !== 0)
    .filter((item) => !item.roles?.length || item.roles.includes(authStore.roleCode))
    .sort((a, b) => (a.sortNo || 0) - (b.sortNo || 0))
})

const pageTitle = computed(() => menus.value.find((m) => m.path === route.path)?.label || '管理后台')

const uiPrefs = reactive({
  elderMode: false,
  fontScale: 'normal',
  contrast: false,
  density: 'comfortable'
})

function applyUiPrefs() {
  const root = document.documentElement
  root.classList.toggle('oa-contrast', uiPrefs.contrast)
  root.classList.toggle('oa-font-large', uiPrefs.fontScale === 'large')
  root.classList.toggle('oa-font-xlarge', uiPrefs.fontScale === 'xlarge')
  root.classList.toggle('oa-density-compact', uiPrefs.density === 'compact')
}

function enableElderMode(enabled) {
  if (enabled) {
    uiPrefs.fontScale = 'xlarge'
    uiPrefs.contrast = true
    uiPrefs.density = 'comfortable'
  }
}

watch(() => uiPrefs.elderMode, (value) => {
  enableElderMode(value)
})

watch(uiPrefs, () => {
  applyUiPrefs()
  localStorage.setItem('oa-ui-prefs', JSON.stringify(uiPrefs))
}, { deep: true })

onMounted(() => {
  const raw = localStorage.getItem('oa-ui-prefs')
  if (raw) {
    try {
      const parsed = JSON.parse(raw)
      Object.assign(uiPrefs, parsed)
    } catch (_) {
      localStorage.removeItem('oa-ui-prefs')
    }
  }
  applyUiPrefs()
  loadMenus()
})

async function loadMenus() {
  try {
    const res = await http.get('/menu-configs/enabled')
    remoteMenus.list = res.data
  } catch (_) {
    remoteMenus.list = []
  }
}

function logout() {
  authStore.logout()
  router.push('/login')
}
</script>

<template>
  <div class="layout-root">
    <aside class="sidebar">
      <div class="brand">
        <span class="brand-dot" />
        老干部中心
      </div>
      <el-menu :default-active="route.path" router class="side-menu" background-color="transparent" text-color="#6a8b81"
               active-text-color="#ffffff">
        <el-menu-item v-for="menu in menus" :key="menu.path" :index="menu.path">
          <el-icon><component :is="menu.icon" /></el-icon>
          <span>{{ menu.label }}</span>
        </el-menu-item>
      </el-menu>
      <div class="sidebar-foot">
        <div class="foot-label">Swiss Clean · Emerald</div>
        <div class="foot-user">{{ authStore.user?.realName || '管理员' }}</div>
      </div>
    </aside>
    <main class="main-panel">
      <header class="header">
        <div class="header-left">
          <h2>{{ pageTitle }}</h2>
          <p>清爽专业、功能不变的界面升级版本</p>
        </div>
        <div class="header-right">
          <el-popover placement="bottom-end" :width="320" trigger="click">
            <template #reference>
              <el-button plain>
                <el-icon><Setting /></el-icon>
                适老设置
              </el-button>
            </template>
            <div class="prefs-panel">
              <div class="prefs-row prefs-row-head">
                <div>
                  <strong>适老化模式</strong>
                  <p>一键启用大字、高对比与舒适间距</p>
                </div>
                <el-switch v-model="uiPrefs.elderMode" />
              </div>
              <div class="prefs-row">
                <span>字号模式</span>
                <el-select v-model="uiPrefs.fontScale" style="width: 140px">
                  <el-option label="标准" value="normal" />
                  <el-option label="大字" value="large" />
                  <el-option label="超大字" value="xlarge" />
                </el-select>
              </div>
              <div class="prefs-row">
                <span>界面密度</span>
                <el-segmented v-model="uiPrefs.density" :options="[{label:'舒适',value:'comfortable'},{label:'紧凑',value:'compact'}]" />
              </div>
              <div class="prefs-row">
                <span>高对比模式</span>
                <el-switch v-model="uiPrefs.contrast" />
              </div>
            </div>
          </el-popover>
          <span class="edition">Swiss Clean / Emerald</span>
          <span class="user-name">{{ authStore.user?.realName || '管理员' }}</span>
          <el-button type="primary" plain @click="logout">退出</el-button>
        </div>
      </header>
      <section class="page-box">
        <router-view />
      </section>
    </main>
  </div>
</template>

<style scoped>
.layout-root { display: flex; min-height: 100vh; background: #f5fbf8; overflow-x: hidden; }
.sidebar {
  width: 248px;
  padding: 22px 14px;
  border-right: 1px solid #e1eee9;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.brand {
  color: #064e3b;
  font-weight: 600;
  font-size: 22px;
  padding: 8px 10px 14px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.brand-dot {
  width: 8px;
  height: 8px;
  border-radius: 999px;
  background: #0f766e;
}
.side-menu { border: none; background: transparent; }
:deep(.side-menu .el-menu-item) {
  height: 44px;
  border-radius: 10px;
  margin-bottom: 4px;
  font-size: 15px;
}
:deep(.side-menu .el-menu-item .el-icon) {
  margin-right: 8px;
  font-size: 14px;
}
:deep(.side-menu .el-menu-item.is-active) {
  background: #0f766e;
  font-weight: 600;
}
.sidebar-foot {
  border: 1px solid #e1eee9;
  border-radius: 12px;
  padding: 10px 12px;
  background: #f7fcfa;
}
.foot-label { font-size: 12px; color: #7ea39a; margin-bottom: 4px; }
.foot-user { font-size: 13px; color: #064e3b; font-weight: 500; }

.main-panel { flex: 1; min-width: 0; padding: 20px 22px; }
.header {
  color: #064e3b;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 4px 2px;
}
.header-left {
  display: flex;
  flex-direction: column;
}
.header h2 { margin: 0; font-size: 28px; font-weight: 600; }
.header p { margin: 6px 0 0; color: #6a8b81; font-size: 15px; }
.header-right { display: flex; align-items: center; gap: 12px; }
.edition {
  background: #ebf6f2;
  color: #0f766e;
  border: 1px solid #cbe7df;
  border-radius: 10px;
  padding: 8px 10px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: .2px;
}
.user-name {
  background: #ffffff;
  border: 1px solid #d5e8e2;
  border-radius: 10px;
  padding: 8px 12px;
  font-size: 13px;
  color: #064e3b;
}
.page-box {
  margin-top: 14px;
  background: #f7fcfa;
  min-height: calc(100vh - 128px);
  min-width: 0;
  border-radius: 14px;
  padding: 16px;
  border: 1px solid #e1eee9;
  overflow-x: hidden;
}

.prefs-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.prefs-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.prefs-row-head {
  align-items: flex-start;
}

.prefs-row-head p {
  margin: 4px 0 0;
  color: #6a8b81;
  font-size: 13px;
}
</style>
