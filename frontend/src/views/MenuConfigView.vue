<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'

const authStore = useAuthStore()
const loading = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const page = reactive({ current: 1, size: 20, total: 0 })
const query = reactive({ keyword: '' })
const form = reactive({ id: null, path: '', name: '', requiredRoles: 'ADMIN,AUDITOR,OPERATOR', sortNo: 1, visible: 1, remark: '' })

const hiddenCount = computed(() => list.value.filter((item) => item.visible === 0).length)

async function load() {
  loading.value = true
  try {
    const res = await http.get('/menu-configs', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { id: null, path: '', name: '', requiredRoles: 'ADMIN,AUDITOR,OPERATOR', sortNo: 1, visible: 1, remark: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  dialogVisible.value = true
}

async function save() {
  if (form.id) await http.put(`/menu-configs/${form.id}`, form)
  else await http.post('/menu-configs', form)
  ElMessage.success(form.id ? '菜单已更新' : '菜单已新增')
  dialogVisible.value = false
  await load()
}

async function removeRow(row) {
  await http.delete(`/menu-configs/${row.id}`)
  ElMessage.success('删除成功')
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">菜单管理</h3>
        <p class="oa-subtitle">维护后台导航名称、显示顺序和可见角色，发布后刷新页面即可生效</p>
      </div>
      <el-button v-if="authStore.canManageUsers" type="primary" @click="openCreate">新增菜单</el-button>
    </div>
    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">当前页菜单</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">导航配置记录数量</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">隐藏菜单</div><div class="oa-summary-value">{{ hiddenCount }}</div><div class="oa-summary-hint">当前页中已隐藏项</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">总记录</div><div class="oa-summary-value">{{ page.total }}</div><div class="oa-summary-hint">全部菜单配置</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">动态生效</div><div class="oa-summary-value">YES</div><div class="oa-summary-hint">侧边导航会读取启用配置</div></div>
    </div>
    <div class="oa-panel">
      <div class="oa-toolbar">
        <el-input v-model="query.keyword" placeholder="搜索菜单名称/路径/角色" style="max-width: 320px" clearable @keyup.enter="load" />
        <el-button plain @click="load">查询</el-button>
      </div>
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <el-table-column prop="sortNo" label="排序" width="90" />
        <el-table-column prop="name" label="菜单名称" min-width="160" />
        <el-table-column prop="path" label="路由路径" min-width="180" />
        <el-table-column prop="requiredRoles" label="角色范围" min-width="200" show-overflow-tooltip />
        <el-table-column label="显示" width="100"><template #default="{ row }"><el-tag :type="row.visible === 1 ? 'success' : 'info'">{{ row.visible === 1 ? '显示' : '隐藏' }}</el-tag></template></el-table-column>
        <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
        <el-table-column v-if="authStore.canManageUsers" label="操作" width="150"><template #default="{ row }"><el-button type="primary" link @click="openEdit(row)">编辑</el-button><el-button type="danger" link @click="removeRow(row)">删除</el-button></template></el-table-column>
      </el-table>
      <el-pagination :total="page.total" :page-size="page.size" :current-page="page.current" layout="total, prev, pager, next" @current-change="(v)=>{page.current=v;load()}" />
    </div>
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑菜单' : '新增菜单'" width="620px">
      <el-form label-width="92px">
        <el-form-item label="菜单名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="路由路径"><el-input v-model="form.path" placeholder="例如 /reports" /></el-form-item>
        <el-form-item label="角色范围"><el-input v-model="form.requiredRoles" placeholder="ADMIN,AUDITOR" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sortNo" :min="1" /></el-form-item>
        <el-form-item label="是否显示"><el-switch v-model="form.visible" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
