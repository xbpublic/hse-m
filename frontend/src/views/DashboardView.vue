<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Bell,
  Calendar,
  EditPen,
  Monitor,
  Refresh,
  UserFilled
} from '@element-plus/icons-vue'
import http from '../api/http'

const router = useRouter()
const loading = ref(false)
const errorMessage = ref('')
const updatedAt = ref('')
const cards = ref({})

const cardMeta = [
  {
    key: 'userAudit',
    title: '用户账号审核',
    routeText: '用户管理 / 注册审核',
    action: '去处理',
    icon: UserFilled,
    tone: 'teal'
  },
  {
    key: 'reservationReview',
    title: '预约情况查看',
    routeText: '活动与预约 / 预约审核',
    action: '查看',
    icon: Calendar,
    tone: 'blue'
  },
  {
    key: 'scheduleEdit',
    title: '课表编辑',
    routeText: '活动与预约 / 周课表',
    action: '编辑',
    icon: EditPen,
    tone: 'violet'
  },
  {
    key: 'contentPush',
    title: '内容推送',
    routeText: '内容发布 / 通知消息',
    action: '新建',
    icon: Bell,
    tone: 'orange'
  },
  {
    key: 'bigScreen',
    title: '大屏管理 / 编辑',
    routeText: '大屏演示 / 预览推送',
    action: '管理',
    icon: Monitor,
    tone: 'slate'
  }
]

const displayCards = computed(() => cardMeta.map((meta) => ({
  ...meta,
  data: cards.value[meta.key] || {
    status: '加载中',
    primaryValue: 0,
    primaryUnit: '',
    secondaryLabel: '待同步',
    secondaryValue: 0,
    targetPath: meta.key === 'bigScreen' ? '/big-screen' : '/dashboard'
  }
})))

function formatTime(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    month: '2-digit',
    day: '2-digit',
    hour12: false
  }).format(date)
}

async function loadWorkbench() {
  loading.value = true
  errorMessage.value = ''
  try {
    const res = await http.get('/dashboard/workbench')
    updatedAt.value = res.data?.updatedAt || ''
    cards.value = res.data?.cards || {}
  } catch (error) {
    errorMessage.value = error.message || '工作台数据加载失败'
  } finally {
    loading.value = false
  }
}

function openCard(card) {
  const path = card.data.targetPath || '/dashboard'
  router.push(path)
}

onMounted(loadWorkbench)
</script>

<template>
  <div class="workbench-page">
    <header class="workbench-tools">
      <p>{{ formatTime(updatedAt) ? `数据同步 ${formatTime(updatedAt)}` : '等待同步' }}</p>
      <button class="refresh-btn" type="button" :disabled="loading" @click="loadWorkbench">
        <el-icon><Refresh /></el-icon>
        <span>{{ loading ? '同步中' : '刷新' }}</span>
      </button>
    </header>

    <el-alert
      v-if="errorMessage"
      class="workbench-alert"
      type="error"
      :title="errorMessage"
      :closable="false"
      show-icon
    />

    <div v-if="loading && !Object.keys(cards).length" class="entry-grid">
      <div v-for="item in cardMeta" :key="item.key" class="entry-card is-loading">
        <el-skeleton animated :rows="4" />
      </div>
    </div>

    <div v-else class="entry-grid">
      <article
        v-for="card in displayCards"
        :key="card.key"
        class="entry-card"
        :class="`tone-${card.tone}`"
      >
        <div class="card-accent" />
        <div class="card-glow" />

        <div class="card-top">
          <div class="card-icon">
            <el-icon><component :is="card.icon" /></el-icon>
          </div>
          <h3>{{ card.title }}</h3>
          <span class="status-pill">{{ card.data.status }}</span>
        </div>

        <div class="card-metric">
          <strong>{{ card.data.primaryValue }}</strong>
          <span>{{ card.data.primaryUnit }}</span>
          <div class="secondary">
            <p>{{ card.data.secondaryLabel }}</p>
            <b>{{ card.data.secondaryValue }}</b>
          </div>
        </div>

        <div class="card-bottom">
          <span>{{ card.routeText }}</span>
          <button type="button" @click="openCard(card)">{{ card.action }}</button>
        </div>
      </article>
    </div>
  </div>
</template>

<style scoped>
.workbench-page {
  min-width: 0;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.workbench-tools {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  margin-bottom: 16px;
}

.workbench-tools p {
  margin: 0;
  color: #94a3b8;
  font-family: var(--oa-font-number);
  font-size: 14px;
  font-weight: 700;
}

.refresh-btn {
  height: 36px;
  border: 1px solid #e2e8f0;
  border-radius: 18px;
  background: rgba(255, 255, 255, .72);
  color: #475569;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 0 15px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 700;
  transition: border-color .18s ease, color .18s ease, transform .18s ease;
}

.refresh-btn:hover:not(:disabled) {
  border-color: rgba(12, 30, 53, .22);
  color: #0c1e35;
  transform: translateY(-1px);
}

.workbench-alert {
  margin-bottom: 14px;
}

.entry-grid {
  --entry-gap: clamp(16px, 1.2vw, 22px);
  flex: 0 0 auto;
  width: 100%;
  max-width: 1320px;
  height: clamp(500px, calc(100vh - 260px), 590px);
  min-height: 0;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  grid-template-rows: repeat(2, minmax(0, 1fr));
  grid-auto-rows: minmax(0, 1fr);
  gap: var(--entry-gap);
  align-items: stretch;
}

.entry-card {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 0;
  min-width: 0;
  overflow: hidden;
  border-radius: 16px;
  border: 1px solid rgba(255, 255, 255, .96);
  background: rgba(255, 255, 255, .9);
  box-shadow: 0 10px 28px rgba(15, 23, 42, .05);
  padding: clamp(22px, 1.55vw, 28px);
  transition: transform .22s ease, box-shadow .22s ease;
}

.entry-card:not(.is-loading):hover {
  transform: translateY(-3px);
  box-shadow: 0 16px 36px rgba(15, 23, 42, .08);
}

.card-accent {
  position: absolute;
  inset: 0 auto auto 0;
  width: 100%;
  height: 3px;
  background: var(--card-accent);
}

.card-glow {
  position: absolute;
  right: -64px;
  top: -68px;
  width: 150px;
  height: 150px;
  border-radius: 999px;
  background: var(--card-glow);
  filter: blur(6px);
}

.card-top,
.card-metric,
.card-bottom {
  position: relative;
  z-index: 1;
}

.card-top {
  display: grid;
  grid-template-columns: 54px minmax(0, 1fr) max-content;
  align-items: start;
  column-gap: 16px;
}

.card-icon {
  width: 54px;
  height: 54px;
  border-radius: 17px;
  display: grid;
  place-items: center;
  background: var(--icon-bg);
  color: var(--card-accent);
  font-size: 24px;
}

.card-top h3 {
  margin: 0;
  color: #111827;
  font-family: var(--oa-font-serif);
  font-size: clamp(20px, 1.2vw, 22px);
  font-weight: 700;
  line-height: 29px;
  letter-spacing: .01em;
}

.status-pill {
  align-self: start;
  justify-self: end;
  min-width: 70px;
  height: 32px;
  border-radius: 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--pill-bg);
  border: 1px solid var(--pill-border);
  color: var(--card-accent);
  font-size: 14px;
  font-weight: 900;
  letter-spacing: .04em;
  padding: 0 14px;
  white-space: nowrap;
}

.card-metric {
  display: grid;
  grid-template-columns: minmax(82px, auto) minmax(30px, auto) minmax(92px, 1fr);
  align-items: end;
  gap: 12px;
  margin-top: clamp(22px, 2vw, 34px);
}

.card-metric strong {
  color: #111827;
  font-family: var(--oa-font-number);
  font-size: clamp(48px, 3.05vw, 60px);
  line-height: .95;
  font-weight: 850;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.01em;
}

.card-metric > span {
  color: #64748b;
  font-size: 16px;
  font-weight: 650;
  padding-bottom: 10px;
}

.secondary {
  padding-bottom: 2px;
}

.secondary p {
  margin: 0 0 6px;
  color: #94a3b8;
  font-size: 14px;
  font-weight: 700;
}

.secondary b {
  color: var(--card-accent);
  font-family: var(--oa-font-number);
  font-size: 20px;
  line-height: 24px;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}

.card-bottom {
  position: absolute;
  left: clamp(22px, 1.55vw, 28px);
  right: clamp(22px, 1.55vw, 28px);
  bottom: clamp(16px, 1.05vw, 22px);
  height: 50px;
  border-top: 1px solid #e8eef3;
  display: flex;
  align-items: end;
  justify-content: space-between;
  gap: 12px;
}

.card-bottom span {
  color: #64748b;
  font-size: 14px;
  line-height: 20px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-bottom button {
  width: 104px;
  height: 36px;
  border: none;
  border-radius: 18px;
  background: #0c1e35;
  color: #fff;
  font-size: 14px;
  font-weight: 800;
  letter-spacing: .04em;
  cursor: pointer;
  box-shadow: 0 7px 15px rgba(15, 23, 42, .12);
  flex: 0 0 auto;
}

.tone-teal {
  --card-accent: #0f766e;
  --card-glow: rgba(45, 212, 191, .22);
  --icon-bg: rgba(204, 251, 241, .7);
  --pill-bg: rgba(204, 251, 241, .72);
  --pill-border: #ccfbf1;
}

.tone-blue {
  --card-accent: #2563eb;
  --card-glow: rgba(96, 165, 250, .2);
  --icon-bg: rgba(219, 234, 254, .7);
  --pill-bg: rgba(219, 234, 254, .72);
  --pill-border: #dbeafe;
}

.tone-violet {
  --card-accent: #7c3aed;
  --card-glow: rgba(167, 139, 250, .18);
  --icon-bg: rgba(237, 233, 254, .7);
  --pill-bg: rgba(237, 233, 254, .72);
  --pill-border: #ede9fe;
}

.tone-orange {
  --card-accent: #ea580c;
  --card-glow: rgba(251, 146, 60, .18);
  --icon-bg: rgba(255, 237, 213, .7);
  --pill-bg: rgba(255, 237, 213, .72);
  --pill-border: #ffedd5;
}

.tone-slate {
  --card-accent: #111827;
  --card-glow: rgba(148, 163, 184, .18);
  --icon-bg: rgba(226, 232, 240, .7);
  --pill-bg: rgba(226, 232, 240, .72);
  --pill-border: #e2e8f0;
}

@media (max-width: 1080px) {
  .entry-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    grid-template-rows: repeat(3, minmax(210px, 1fr));
    min-height: 660px;
  }
}

@media (max-width: 860px) {
  .workbench-page {
    height: auto;
    overflow: visible;
  }

  .entry-grid {
    grid-template-columns: 1fr;
    grid-template-rows: repeat(5, 204px);
    min-height: auto;
  }
}
</style>
