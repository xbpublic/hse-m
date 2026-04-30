<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'

const loading = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const page = reactive({ current: 1, size: 10, total: 0 })
const query = reactive({ typeCode: '' })
const form = reactive({ id: null, typeCode: '', itemCode: '', itemName: '', itemValue: '', sortNo: 1, status: 1, remark: '' })

const enabledCount = computed(() => list.value.filter((item) => item.status === 1).length)
const typeCount = computed(() => new Set(list.value.map((item) => item.typeCode)).size)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/dictionaries', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

const openCreate = () => {
  Object.assign(form, { id: null, typeCode: '', itemCode: '', itemName: '', itemValue: '', sortNo: 1, status: 1, remark: '' })
  dialogVisible.value = true
}

const openEdit = (row) => {
  Object.assign(form, row)
  dialogVisible.value = true
}

const save = async () => {
  if (form.id) {
    await http.put(`/dictionaries/${form.id}`, form)
    ElMessage.success('更新成功')
  } else {
    await http.post('/dictionaries', form)
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
  await load()
}

const removeRow = async (row) => {
  await http.delete(`/dictionaries/${row.id}`)
  ElMessage.success('删除成功')
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">数据字典</h3>
        <p class="oa-subtitle">统一管理场地类型、状态码与业务基础枚举</p>
      </div>
      <el-button type="primary" @click="openCreate">新增字典项</el-button>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">当前页条目</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">当前分页返回的数据数量</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">启用条目</div><div class="oa-summary-value">{{ enabledCount }}</div><div class="oa-summary-hint">状态为启用的字典项</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">字典类型</div><div class="oa-summary-value">{{ typeCount }}</div><div class="oa-summary-hint">当前页包含的类型种类</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">总记录数</div><div class="oa-summary-value">{{ page.total }}</div><div class="oa-summary-hint">系统中的字典总量</div></div>
    </div>

    <div class="oa-panel">
      <div class="oa-toolbar">
        <el-input v-model="query.typeCode" placeholder="按字典类型搜索" style="max-width: 280px" clearable @keyup.enter="load" />
        <el-button plain @click="load">查询</el-button>
      </div>
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <template #empty><el-empty class="oa-empty" description="暂无字典数据" /></template>
        <el-table-column prop="typeCode" label="类型编码" min-width="140" />
        <el-table-column prop="itemCode" label="项目编码" min-width="130" />
        <el-table-column prop="itemName" label="项目名称" min-width="140" />
        <el-table-column prop="itemValue" label="项目值" min-width="140" />
        <el-table-column prop="sortNo" label="排序" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
            <el-button type="danger" link @click="removeRow(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination :total="page.total" :page-size="page.size" :current-page="page.current" layout="total, prev, pager, next" @current-change="(v)=>{page.current=v;load()}" />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑字典项' : '新增字典项'" width="620px">
      <el-form label-width="96px">
        <el-form-item label="类型编码"><el-input v-model="form.typeCode" /></el-form-item>
        <el-form-item label="项目编码"><el-input v-model="form.itemCode" /></el-form-item>
        <el-form-item label="项目名称"><el-input v-model="form.itemName" /></el-form-item>
        <el-form-item label="项目值"><el-input v-model="form.itemValue" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sortNo" :min="1" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
