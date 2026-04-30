<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { isSafePublicFileValue, resolvePublicFileUrl } from '../utils/file-url'

const authStore = useAuthStore()
const loading = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const page = reactive({ current: 1, size: 10, total: 0 })
const query = reactive({ keyword: '' })
const form = reactive({ id: null, title: '', imageUrl: '', linkUrl: '', targetType: 'INTERNAL', sortNo: 1, status: 1, description: '' })

const enabledCount = computed(() => list.value.filter((item) => item.status === 1).length)
const previewUrl = computed(() => resolvePublicFileUrl(form.imageUrl))

async function load() {
  loading.value = true
  try {
    const res = await http.get('/banners', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, { id: null, title: '', imageUrl: '', linkUrl: '', targetType: 'INTERNAL', sortNo: 1, status: 1, description: '' })
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, row)
  dialogVisible.value = true
}

async function save() {
  if (!form.title.trim()) {
    ElMessage.error('标题不能为空')
    return
  }
  if (!isSafePublicFileValue(form.imageUrl)) {
    ElMessage.error('图片地址需为公开 http/https 地址或以 / 开头的站内相对路径，且不能使用本地测试地址')
    return
  }
  if (form.id) await http.put(`/banners/${form.id}`, form)
  else await http.post('/banners', form)
  ElMessage.success(form.id ? '更新成功' : '新增成功')
  dialogVisible.value = false
  await load()
}

const resolvePreview = (value) => resolvePublicFileUrl(value)

const previewStatus = (value) => {
  if (!value) return '未配置'
  return resolvePublicFileUrl(value) ? '可预览' : '地址待整改'
}

async function removeRow(row) {
  await http.delete(`/banners/${row.id}`)
  ElMessage.success('删除成功')
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">Banner管理</h3>
        <p class="oa-subtitle">维护首页宣传位内容、跳转地址与投放顺序，便于后续移动端复用</p>
      </div>
      <el-button v-if="authStore.canManageUsers" type="primary" @click="openCreate">新增Banner</el-button>
    </div>
    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">当前页Banner</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">当前分页宣传位数量</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">启用Banner</div><div class="oa-summary-value">{{ enabledCount }}</div><div class="oa-summary-hint">可对外展示的宣传位</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">总记录</div><div class="oa-summary-value">{{ page.total }}</div><div class="oa-summary-hint">系统累计宣传位</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">投放模式</div><div class="oa-summary-value">内链</div><div class="oa-summary-hint">当前以系统内部跳转为主</div></div>
    </div>
    <div class="oa-panel">
      <div class="oa-toolbar">
        <el-input v-model="query.keyword" placeholder="搜索标题或投放类型" style="max-width: 320px" clearable @keyup.enter="load" />
        <el-button plain @click="load">查询</el-button>
      </div>
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <el-table-column prop="sortNo" label="排序" width="80" />
        <el-table-column prop="title" label="标题" min-width="160" />
        <el-table-column label="图片资源" min-width="260">
          <template #default="{ row }">
            <div class="image-cell">
              <el-image v-if="resolvePreview(row.imageUrl)" :src="resolvePreview(row.imageUrl)" fit="cover" class="banner-thumb" :preview-src-list="[resolvePreview(row.imageUrl)]" preview-teleported />
              <div v-else class="banner-thumb banner-thumb-empty">无预览</div>
              <div class="image-meta">
                <div class="image-status">{{ previewStatus(row.imageUrl) }}</div>
                <div class="image-url">{{ row.imageUrl || '--' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="linkUrl" label="跳转地址" min-width="180" show-overflow-tooltip />
        <el-table-column prop="targetType" label="跳转类型" width="110" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template></el-table-column>
        <el-table-column v-if="authStore.canManageUsers" label="操作" width="150"><template #default="{ row }"><el-button type="primary" link @click="openEdit(row)">编辑</el-button><el-button type="danger" link @click="removeRow(row)">删除</el-button></template></el-table-column>
      </el-table>
      <el-pagination :total="page.total" :page-size="page.size" :current-page="page.current" layout="total, prev, pager, next" @current-change="(v)=>{page.current=v;load()}" />
    </div>
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑Banner' : '新增Banner'" width="640px">
      <el-form label-width="92px">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="图片地址">
          <el-input v-model="form.imageUrl" placeholder="https://cdn.example.com/banner.jpg 或 /static/banner.jpg" />
        </el-form-item>
        <el-form-item label="预览校验">
          <div class="dialog-preview-wrap">
            <el-tag :type="previewUrl ? 'success' : 'warning'" effect="plain">{{ previewUrl ? '地址可预览' : '请使用公开可访问地址' }}</el-tag>
            <el-image v-if="previewUrl" :src="previewUrl" fit="cover" class="dialog-preview" :preview-src-list="[previewUrl]" preview-teleported />
          </div>
        </el-form-item>
        <el-form-item label="跳转地址"><el-input v-model="form.linkUrl" /></el-form-item>
        <el-form-item label="跳转类型"><el-select v-model="form.targetType" style="width: 100%"><el-option label="内部链接" value="INTERNAL" /><el-option label="外部链接" value="EXTERNAL" /></el-select></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sortNo" :min="1" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="dialogVisible=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.image-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.banner-thumb {
  width: 72px;
  height: 44px;
  border-radius: 10px;
  border: 1px solid #d6ebe3;
  background: #f5fbf8;
  flex-shrink: 0;
}

.banner-thumb-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  color: #7b9a90;
  font-size: 12px;
}

.image-meta {
  min-width: 0;
}

.image-status {
  color: #0f766e;
  font-size: 12px;
  font-weight: 600;
  margin-bottom: 4px;
}

.image-url {
  color: #4f6d64;
  font-size: 12px;
  word-break: break-all;
}

.dialog-preview-wrap {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.dialog-preview {
  width: 240px;
  height: 120px;
  border-radius: 14px;
  border: 1px solid #d6ebe3;
  background: #f5fbf8;
}
</style>
