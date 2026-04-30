<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'

const loading = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const form = reactive({ id: null, name: '', certificateTypeName: '', processingDays: 3, needPhoto: 1, status: 1, materialRequirement: '', description: '' })

const activeCount = computed(() => list.value.filter((item) => item.status === 1).length)
const avgDays = computed(() => list.value.length ? Math.round(list.value.reduce((sum, item) => sum + item.processingDays, 0) / list.value.length) : 0)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/certificate-rules')
    list.value = res.data
  } finally {
    loading.value = false
  }
}

const openCreate = () => {
  Object.assign(form, { id: null, name: '', certificateTypeName: '', processingDays: 3, needPhoto: 1, status: 1, materialRequirement: '', description: '' })
  dialogVisible.value = true
}

const openEdit = (row) => {
  Object.assign(form, row)
  dialogVisible.value = true
}

const save = async () => {
  if (form.id) {
    await http.put(`/certificate-rules/${form.id}`, form)
    ElMessage.success('更新成功')
  } else {
    await http.post('/certificate-rules', form)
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
        <h3 class="oa-title">证件规则</h3>
        <p class="oa-subtitle">维护材料要求、办理时长和照片提交规范</p>
      </div>
      <el-button type="primary" @click="openCreate">新增规则</el-button>
    </div>
    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">规则总数</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">当前系统中的证件规则</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">启用规则</div><div class="oa-summary-value">{{ activeCount }}</div><div class="oa-summary-hint">当前生效的办理规则</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">平均办理天数</div><div class="oa-summary-value">{{ avgDays }}</div><div class="oa-summary-hint">规则集中定义的平均时长</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">照片要求</div><div class="oa-summary-value">{{ list.some(v => v.needPhoto === 1) ? '需要' : '可选' }}</div><div class="oa-summary-hint">用于辅助材料检查与提醒</div></div>
    </div>
    <div class="oa-panel">
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <template #empty><el-empty class="oa-empty" description="暂无证件规则" /></template>
        <el-table-column prop="name" label="规则名称" min-width="180" />
        <el-table-column prop="certificateTypeName" label="证件类型" min-width="140" />
        <el-table-column prop="processingDays" label="办理天数" width="110" />
        <el-table-column label="照片要求" width="110"><template #default="{ row }">{{ row.needPhoto === 1 ? '需要' : '不需要' }}</template></el-table-column>
        <el-table-column prop="materialRequirement" label="材料要求" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="120"><template #default="{ row }"><el-button type="primary" link @click="openEdit(row)">编辑</el-button></template></el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑证件规则' : '新增证件规则'" width="620px">
      <el-form label-width="100px">
        <el-form-item label="规则名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="证件类型"><el-input v-model="form.certificateTypeName" /></el-form-item>
        <el-form-item label="办理天数"><el-input-number v-model="form.processingDays" :min="1" /></el-form-item>
        <el-form-item label="需照片"><el-switch v-model="form.needPhoto" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="启用状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="材料要求"><el-input v-model="form.materialRequirement" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
