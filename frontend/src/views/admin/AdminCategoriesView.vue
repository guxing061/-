<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { adminApi, catalogApi, type CategoryNode } from '../../api'

const categories = ref<CategoryNode[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
const creatingParentId = ref<number | null>(null)
const form = reactive({ name: '', sortOrder: 0 })

const dialogTitle = computed(() => {
  if (editingId.value) return '编辑分类'
  return creatingParentId.value ? '新增二级分类' : '新增顶级分类'
})

async function loadCategories() {
  loading.value = true
  try {
    categories.value = await catalogApi.categories()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function openCreateTop() {
  editingId.value = null
  creatingParentId.value = null
  form.name = ''
  form.sortOrder = 0
  dialogVisible.value = true
}

function openCreateChild(row: CategoryNode) {
  editingId.value = null
  creatingParentId.value = row.id
  form.name = ''
  form.sortOrder = row.children.length + 1
  dialogVisible.value = true
}

function openEdit(row: CategoryNode) {
  editingId.value = row.id
  creatingParentId.value = null
  form.name = row.name
  form.sortOrder = row.sortOrder
  dialogVisible.value = true
}

function joinChildNames(children: CategoryNode[]): string {
  return children.map((child) => child.name).join('、')
}

async function saveCategory() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入分类名称')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await adminApi.updateCategory(editingId.value, {
        name: form.name.trim(),
        sortOrder: Number(form.sortOrder) || 0,
      })
      ElMessage.success('分类已更新')
    } else {
      await adminApi.createCategory({
        name: form.name.trim(),
        parentId: creatingParentId.value ?? 0,
        sortOrder: Number(form.sortOrder) || 0,
      })
      ElMessage.success('分类已新增')
    }
    dialogVisible.value = false
    await loadCategories()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    saving.value = false
  }
}

async function removeCategory(row: CategoryNode) {
  try {
    await ElMessageBox.confirm(
      `确定删除分类「${row.name}」吗？有子分类或商品时不允许删除。`,
      '删除分类',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await adminApi.removeCategory(row.id)
    ElMessage.success('分类已删除')
    await loadCategories()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

onMounted(() => {
  loadCategories()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">CATEGORIES</p>
        <h1>分类管理</h1>
        <p>分类最多支持两级，商品只能挂在二级分类下；有子分类或商品的分类不能删除。</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreateTop">新增顶级分类</el-button>
    </div>

    <section class="table-panel surface-card">
      <el-table
        v-loading="loading"
        :data="categories"
        row-key="id"
        :tree-props="{ children: 'children' }"
        default-expand-all
      >
        <el-table-column prop="name" label="分类名称" min-width="220" />
        <el-table-column label="层级" width="100">
          <template #default="{ row }">
            <el-tag :type="row.parentId === 0 ? 'warning' : 'success'" effect="light" size="small">
              {{ row.parentId === 0 ? '顶级' : '二级' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="90" />
        <el-table-column label="子分类" min-width="220">
          <template #default="{ row }">
            <span v-if="row.children.length">
              {{ joinChildNames(row.children) }}
            </span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.parentId === 0"
              link
              type="primary"
              @click="openCreateChild(row)"
            >
              添加子分类
            </el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="removeCategory(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="440px">
      <el-form label-width="82px">
        <el-form-item label="分类名称" required>
          <el-input v-model="form.name" maxlength="50" placeholder="请输入分类名称" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
          <span class="form-hint">数字越小越靠前</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveCategory">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.eyebrow {
  margin: 0 0 8px;
  color: #b38f70;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.2em;
}

.admin-page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 20px;
}

.admin-page-head h1 {
  margin: 0;
  color: var(--deep);
  font-size: 30px;
  letter-spacing: 0.04em;
}

.admin-page-head p:last-child {
  margin: 8px 0 0;
  color: #938071;
  font-size: 13px;
}

.table-panel {
  padding: 18px 20px;
}

.form-hint {
  margin-left: 12px;
  color: #a18a77;
  font-size: 12px;
}

@media (max-width: 760px) {
  .admin-page-head {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
