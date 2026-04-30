<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'

const loading = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const form = reactive({ id: null, name: '', advanceDays: 2, maxDurationHours: 4, allowCancelHoursBefore: 12, requireApproval: 1, status: 1, description: '' })

const activeCount = computed(() => list.value.filter((item) => item.status === 1).length)
const avgAdvance = computed(() => list.value.length ? Math.round(list.value.reduce((sum, item) => sum + item.advanceDays, 0) / list.value.length) : 0)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/reservation-rules')
    list.value = res.data
  } finally {
    loading.value = false
  }
}

const openCreate = () => {
  Object.assign(form, { id: null, name: '', advanceDays: 2, maxDurationHours: 4, allowCancelHoursBefore: 12, requireApproval: 1, status: 1, description: '' })
  dialogVisible.value = true
}

const openEdit = (row) => {
  Object.assign(form, row)
  dialogVisible.value = true
}

const save = async () => {
  if (form.id) {
    await http.put(`/reservation-rules/${form.id}`, form)
    ElMessage.success('更新成功')
  } else {
    await http.post('/reservation-rules', form)
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">预约规则</h3>
        <p class="oa-subtitle">配置可提前预约时间、活动时长与取消窗口</p>
      </div>
      <el-button type="primary" @click="openCreate">新增规则</el-button>
    </div>
    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">规则总数</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">当前系统中的预约规则</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">启用规则</div><div class="oa-summary-value">{{ activeCount }}</div><div class="oa-summary-hint">参与业务生效的规则</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">平均提前天数</div><div class="oa-summary-value">{{ avgAdvance }}</div><div class="oa-summary-hint">用户平均需提前预约天数</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">审核模式</div><div class="oa-summary-value">{{ list.some(v => v.requireApproval === 1) ? '人工审核' : '自动' }}</div><div class="oa-summary-hint">当前规则集中的默认审核趋势</div></div>
    </div>
    <div class="oa-panel">
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <template #empty><el-empty class="oa-empty" description="暂无预约规则" /></template>
        <el-table-column prop="name" label="规则名称" min-width="180" />
        <el-table-column prop="advanceDays" label="提前预约(天)" width="120" />
        <el-table-column prop="maxDurationHours" label="最长时长(小时)" width="140" />
        <el-table-column prop="allowCancelHoursBefore" label="取消窗口(小时)" width="140" />
        <el-table-column label="审核要求" width="110"><template #default="{ row }">{{ row.requireApproval === 1 ? '需审核' : '自动通过' }}</template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="120"><template #default="{ row }"><el-button type="primary" link @click="openEdit(row)">编辑</el-button></template></el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑预约规则' : '新增预约规则'" width="620px">
      <el-form label-width="110px">
        <el-form-item label="规则名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="提前预约天数"><el-input-number v-model="form.advanceDays" :min="0" /></el-form-item>
        <el-form-item label="最长时长小时"><el-input-number v-model="form.maxDurationHours" :min="1" /></el-form-item>
        <el-form-item label="取消提前小时"><el-input-number v-model="form.allowCancelHoursBefore" :min="0" /></el-form-item>
        <el-form-item label="是否需审核"><el-switch v-model="form.requireApproval" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="启用状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
