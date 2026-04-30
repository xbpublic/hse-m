<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'

const authStore = useAuthStore()
const loading = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const page = reactive({ current: 1, size: 10, total: 0 })
const query = reactive({ keyword: '' })
const form = reactive({ id: null, code: '', name: '', leader: '', contactPhone: '', description: '', status: 1 })

const enabledCount = computed(() => list.value.filter((item) => item.status === 1).length)

async function load() {
  loading.value = true
  try {
    const res = await http.get('/departments', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { id: null, code: '', name: '', leader: '', contactPhone: '', description: '', status: 1 })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  dialogVisible.value = true
}

async function save() {
  if (form.id) await http.put(`/departments/${form.id}`, form)
  else await http.post('/departments', form)
  ElMessage.success(form.id ? '更新成功' : '新增成功')
  dialogVisible.value = false
  await load()
}

async function removeRow(row) {
  await http.delete(`/departments/${row.id}`)
  ElMessage.success('删除成功')
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">部门管理</h3>
        <p class="oa-subtitle">维护部门编码、负责人和联络信息，支撑组织管理基础数据</p>
      </div>
      <el-button v-if="authStore.canManageUsers" type="primary" @click="openCreate">新增部门</el-button>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">当前页部门</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">本页展示的组织单元</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">启用部门</div><div class="oa-summary-value">{{ enabledCount }}</div><div class="oa-summary-hint">正常使用的部门配置</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">总记录</div><div class="oa-summary-value">{{ page.total }}</div><div class="oa-summary-hint">系统累计部门数量</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">组织基础</div><div class="oa-summary-value">OK</div><div class="oa-summary-hint">已可供岗位模块引用</div></div>
    </div>

    <div class="oa-panel">
      <div class="oa-toolbar">
        <el-input v-model="query.keyword" placeholder="搜索部门名称/编码/负责人" style="max-width: 320px" clearable @keyup.enter="load" />
        <el-button plain @click="load">查询</el-button>
      </div>
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <el-table-column prop="code" label="部门编码" min-width="140" />
        <el-table-column prop="name" label="部门名称" min-width="160" />
        <el-table-column prop="leader" label="负责人" width="120" />
        <el-table-column prop="contactPhone" label="联系电话" width="140" />
        <el-table-column prop="description" label="说明" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template></el-table-column>
        <el-table-column v-if="authStore.canManageUsers" label="操作" width="150"><template #default="{ row }"><el-button type="primary" link @click="openEdit(row)">编辑</el-button><el-button type="danger" link @click="removeRow(row)">删除</el-button></template></el-table-column>
      </el-table>
      <el-pagination :total="page.total" :page-size="page.size" :current-page="page.current" layout="total, prev, pager, next" @current-change="(v)=>{page.current=v;load()}" />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑部门' : '新增部门'" width="620px">
      <el-form label-width="92px">
        <el-form-item label="部门编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="部门名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="负责人"><el-input v-model="form.leader" /></el-form-item>
        <el-form-item label="联系电话"><el-input v-model="form.contactPhone" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
