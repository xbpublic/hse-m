<script setup>
import { computed, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import http from '../api/http'
import { DataAnalysis, DocumentChecked, Histogram, Promotion } from '@element-plus/icons-vue'

const pieRef = ref(null)
const certPieRef = ref(null)
const latestNotifications = ref([])
const reservationStats = ref({ pending: 0, approved: 0, rejected: 0 })
const certificateStats = ref({ pending: 0, approved: 0, rejected: 0 })

const reservationTotal = computed(() => reservationStats.value.pending + reservationStats.value.approved + reservationStats.value.rejected)
const certificateTotal = computed(() => certificateStats.value.pending + certificateStats.value.approved + certificateStats.value.rejected)

const renderCharts = async () => {
  const res = await http.get('/reports/overview')
  const reservationStatus = res.data.reservationStatus
  const certificateStatus = res.data.certificateStatus
  latestNotifications.value = res.data.latestNotifications || []
  reservationStats.value = reservationStatus
  certificateStats.value = certificateStatus

  const reservationChart = echarts.init(pieRef.value)
  reservationChart.setOption({
    title: { text: '预约状态分布', left: 'center', textStyle: { fontSize: 14 } },
    tooltip: { trigger: 'item' },
    series: [{
      type: 'pie',
      radius: ['45%', '70%'],
      color: ['#0f766e', '#14b8a6', '#f59e0b'],
      data: [
        { name: '待审核', value: reservationStatus.pending || 0 },
        { name: '已通过', value: reservationStatus.approved || 0 },
        { name: '已驳回', value: reservationStatus.rejected || 0 }
      ]
    }]
  })

  const certificateChart = echarts.init(certPieRef.value)
  certificateChart.setOption({
    title: { text: '证件状态分布', left: 'center', textStyle: { fontSize: 14 } },
    tooltip: { trigger: 'item' },
    series: [{
      type: 'pie',
      radius: ['45%', '70%'],
      color: ['#0f766e', '#22c55e', '#ef4444'],
      data: [
        { name: '待审核', value: certificateStatus.pending || 0 },
        { name: '已通过', value: certificateStatus.approved || 0 },
        { name: '已驳回', value: certificateStatus.rejected || 0 }
      ]
    }]
  })
}

onMounted(renderCharts)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">统计报表中心</h3>
        <p class="oa-subtitle">观察业务状态分布与近期通知动态</p>
      </div>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Histogram /></el-icon>预约统计总量</div>
        <div class="oa-summary-value">{{ reservationTotal }}</div>
        <div class="oa-summary-hint">待审 {{ reservationStats.pending }} / 通过 {{ reservationStats.approved }}</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><DocumentChecked /></el-icon>证件统计总量</div>
        <div class="oa-summary-value">{{ certificateTotal }}</div>
        <div class="oa-summary-hint">待审 {{ certificateStats.pending }} / 通过 {{ certificateStats.approved }}</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Promotion /></el-icon>最近通知</div>
        <div class="oa-summary-value">{{ latestNotifications.length }}</div>
        <div class="oa-summary-hint">默认展示最近 Top5 通知</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><DataAnalysis /></el-icon>报表刷新</div>
        <div class="oa-summary-value">实时</div>
        <div class="oa-summary-hint">进入页面自动获取最新统计</div>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :span="12"><div class="oa-panel"><div ref="pieRef" class="chart" /></div></el-col>
      <el-col :span="12"><div class="oa-panel"><div ref="certPieRef" class="chart" /></div></el-col>
    </el-row>
    <div class="oa-panel" style="margin-top: 16px">
      <div class="oa-toolbar"><h3 class="oa-title">最新通知（Top 5）</h3></div>
      <el-timeline>
        <el-timeline-item v-for="item in latestNotifications" :key="item.id" :timestamp="item.publishTime">
          <strong>{{ item.title }}</strong>
          <div class="timeline-content">{{ item.content }}</div>
        </el-timeline-item>
      </el-timeline>
    </div>
  </div>
</template>

<style scoped>
.chart { width: 100%; height: 320px; }
.timeline-content { margin-top: 6px; color: #628176; }
</style>
