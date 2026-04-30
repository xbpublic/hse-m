<script setup>
import { onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import http from '../api/http'
import { Calendar, OfficeBuilding, Tickets, User } from '@element-plus/icons-vue'

const overview = ref({
  userCount: 0,
  venueCount: 0,
  reservationCount: 0,
  reservationPending: 0,
  certificatePending: 0
})
const chartRef = ref(null)
const trendChartRef = ref(null)

const loadData = async () => {
  const [overviewRes, trendRes] = await Promise.all([
    http.get('/dashboard/overview'),
    http.get('/dashboard/trend')
  ])
  overview.value = overviewRes.data

  const statusChart = echarts.init(chartRef.value)
  statusChart.setOption({
    animationDuration: 760,
    animationEasing: 'cubicOut',
    tooltip: {},
    grid: { left: 36, right: 24, top: 36, bottom: 26 },
    xAxis: { type: 'category', data: ['预约待审', '预约通过', '预约驳回', '证件待审'] },
    yAxis: { type: 'value' },
    series: [{
      type: 'bar',
      data: [
        overview.value.reservationPending || 0,
        overview.value.reservationApproved || 0,
        overview.value.reservationRejected || 0,
        overview.value.certificatePending || 0
      ],
      itemStyle: {
        borderRadius: [8, 8, 0, 0],
        color: '#0f766e'
      }
    }]
  })

  const trendChart = echarts.init(trendChartRef.value)
  trendChart.setOption({
    animationDuration: 860,
    animationEasing: 'quarticOut',
    tooltip: { trigger: 'axis' },
    legend: { data: ['预约申请', '证件申请'] },
    grid: { left: 36, right: 24, top: 46, bottom: 26 },
    xAxis: { type: 'category', data: trendRes.data.days },
    yAxis: { type: 'value' },
    series: [
      {
        name: '预约申请',
        type: 'line',
        smooth: true,
        data: trendRes.data.reservationValues,
        areaStyle: { color: 'rgba(15,118,110,0.14)' },
        lineStyle: { color: '#0f766e' }
      },
      {
        name: '证件申请',
        type: 'line',
        smooth: true,
        data: trendRes.data.certificateValues,
        areaStyle: { color: 'rgba(20,184,166,0.12)' },
        lineStyle: { color: '#14b8a6' }
      }
    ]
  })
}

onMounted(loadData)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title main-title">系统态势总览</h3>
        <p class="oa-subtitle">聚焦预约、证件与场地运行状态，支持日常精细化运营决策</p>
      </div>
    </div>
    <div class="kpi-grid mb16">
      <div class="glass-kpi kpi-aqua">
        <p><el-icon><User /></el-icon>管理用户</p>
        <h2>{{ overview.userCount || 0 }}</h2>
      </div>
      <div class="glass-kpi kpi-mint">
        <p><el-icon><OfficeBuilding /></el-icon>场地总量</p>
        <h2>{{ overview.venueCount || 0 }}</h2>
      </div>
      <div class="glass-kpi kpi-sea">
        <p><el-icon><Calendar /></el-icon>预约总量</p>
        <h2>{{ overview.reservationCount || 0 }}</h2>
      </div>
      <div class="glass-kpi kpi-emerald">
        <p><el-icon><Tickets /></el-icon>证件总量</p>
        <h2>{{ overview.certificateCount || 0 }}</h2>
      </div>
    </div>
    <div class="oa-panel">
      <div ref="chartRef" class="chart" />
    </div>
    <div class="oa-panel">
      <div ref="trendChartRef" class="chart" />
    </div>
  </div>
</template>

<style scoped>
.mb16 { margin-bottom: 16px; }
.main-title {
  font-family: "Newsreader", "PingFang SC", serif;
  font-size: 34px;
  letter-spacing: .3px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.glass-kpi {
  position: relative;
  overflow: hidden;
  border-radius: 16px;
  border: 1px solid rgba(255, 255, 255, 0.68);
  padding: 14px 16px;
  backdrop-filter: blur(8px);
  box-shadow: 0 10px 24px rgba(15, 118, 110, 0.1);
  transition: transform .26s ease, box-shadow .26s ease;
}

.glass-kpi::after {
  content: '';
  position: absolute;
  inset: -45% auto auto -18%;
  width: 130px;
  height: 130px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.35);
  filter: blur(16px);
}

.glass-kpi p {
  margin: 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #3f6f62;
}

.glass-kpi h2 {
  margin: 8px 0 0;
  font-family: "Space Grotesk", "Inter", sans-serif;
  font-size: 34px;
  font-weight: 700;
  color: #074f3d;
}

.glass-kpi:hover {
  transform: translateY(-2px);
  box-shadow: 0 14px 28px rgba(15, 118, 110, 0.14);
}

.kpi-aqua { background: linear-gradient(135deg, #f0fbfa 0%, #defff9 100%); }
.kpi-mint { background: linear-gradient(135deg, #f2fff8 0%, #e5fff2 100%); }
.kpi-sea { background: linear-gradient(135deg, #eefcfd 0%, #dff7ff 100%); }
.kpi-emerald { background: linear-gradient(135deg, #effcf7 0%, #dff7ec 100%); }

.chart { width: 100%; height: 350px; }

@media (max-width: 1280px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
