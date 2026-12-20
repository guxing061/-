<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Upload } from '@element-plus/icons-vue'
import {
  adminApi,
  catalogApi,
  type CategoryNode,
  type PageData,
  type ProductImage,
  type ProductListItem,
  type QueryParams,
  type Sku,
} from '../../api'
import { categoryFilterOptions, formatMoney, leafCategoryOptions } from '../../utils/format'

const pageSize = 8
const loading = ref(false)
const keyword = ref('')
const categoryFilterId = ref(0)
const statusFilter = ref('')
const page = ref(1)
const categories = ref<CategoryNode[]>([])
const products = ref<PageData<ProductListItem>>({
  content: [],
  total: 0,
  page: 1,
  size: pageSize,
  totalPages: 0,
})

const categoryFilters = computed(() => categoryFilterOptions(categories.value))
const categoryLeaves = computed(() => leafCategoryOptions(categories.value))

const formDialogVisible = ref(false)
const formSaving = ref(false)
const editingProductId = ref<number | null>(null)
const form = reactive({
  productName: '',
  categoryId: null as number | null,
  brand: '',
  description: '',
  status: 1,
  skus: [{ spec: '', price: 0, stock: 0 }],
})
const formTitle = computed(() => (editingProductId.value ? '编辑商品' : '新增商品'))

const skuDialogVisible = ref(false)
const skuProductId = ref<number | null>(null)
const skuProductName = ref('')
const skuRows = ref<Sku[]>([])
const newSku = reactive({ spec: '', price: 0, stock: 0 })
const skuSavingId = ref<number | null>(null)
const skuAdding = ref(false)

const imageDialogVisible = ref(false)
const imageProductId = ref<number | null>(null)
const imageProductName = ref('')
const images = ref<ProductImage[]>([])
const uploading = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)
const imagePrimaryId = ref<number | null>(null)
const imageRemovingId = ref<number | null>(null)

async function loadCategories() {
  try {
    categories.value = await catalogApi.categories()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function loadProducts() {
  loading.value = true
  try {
    const params: QueryParams = {
      page: page.value,
      size: pageSize,
      keyword: keyword.value.trim() || undefined,
      categoryId: categoryFilterId.value || undefined,
      status: statusFilter.value === '' ? undefined : Number(statusFilter.value),
    }
    products.value = await adminApi.products(params)
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadProducts()
}

function resetFilters() {
  keyword.value = ''
  categoryFilterId.value = 0
  statusFilter.value = ''
  page.value = 1
  loadProducts()
}

function changePage(value: number) {
  page.value = value
  loadProducts()
}

function openCreateProduct() {
  editingProductId.value = null
  form.productName = ''
  form.categoryId = categoryLeaves.value[0]?.id ?? null
  form.brand = ''
  form.description = ''
  form.status = 1
  form.skus = [{ spec: '', price: 0, stock: 0 }]
  formDialogVisible.value = true
}

async function openEditProduct(row: ProductListItem) {
  try {
    const detail = await adminApi.product(row.productId)
    editingProductId.value = detail.productId
    form.productName = detail.productName
    form.categoryId = detail.categoryId
    form.brand = detail.brand ?? ''
    form.description = detail.description ?? ''
    form.status = detail.status
    form.skus = []
    formDialogVisible.value = true
  } catch {
    // The shared axios interceptor displays the error.
  }
}

function addFormSku() {
  form.skus.push({ spec: '', price: 0, stock: 0 })
}

function removeFormSku(index: number) {
  if (form.skus.length <= 1) return
  form.skus.splice(index, 1)
}

async function saveProduct() {
  if (!form.productName.trim()) {
    ElMessage.warning('请输入商品名称')
    return
  }
  const categoryId = form.categoryId
  if (!categoryId) {
    ElMessage.warning('请选择所属二级分类')
    return
  }
  if (!editingProductId.value) {
    for (const sku of form.skus) {
      if (!sku.spec.trim()) {
        ElMessage.warning('请填写所有规格名称')
        return
      }
      if (!Number.isFinite(Number(sku.price)) || Number(sku.price) < 0) {
        ElMessage.warning('规格价格不能小于 0')
        return
      }
      if (!Number.isFinite(Number(sku.stock)) || Number(sku.stock) < 0) {
        ElMessage.warning('规格库存不能小于 0')
        return
      }
    }
  }
  formSaving.value = true
  try {
    const base = {
      productName: form.productName.trim(),
      categoryId,
      brand: form.brand.trim(),
      description: form.description.trim(),
      status: form.status,
    }
    if (editingProductId.value) {
      await adminApi.updateProduct(editingProductId.value, base)
      ElMessage.success('商品已更新')
    } else {
      await adminApi.createProduct({
        ...base,
        skus: form.skus.map((sku) => ({
          spec: sku.spec.trim(),
          price: Number(sku.price),
          stock: Number(sku.stock),
        })),
      })
      ElMessage.success('商品已创建')
    }
    formDialogVisible.value = false
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    formSaving.value = false
  }
}

async function deleteProduct(row: ProductListItem) {
  try {
    await ElMessageBox.confirm(
      `确定删除商品「${row.productName}」吗？只有没有订单和库存流水的商品才可物理删除，否则请下架。`,
      '删除商品',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await adminApi.removeProduct(row.productId)
    ElMessage.success('商品已删除')
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function refreshSkuRows() {
  if (!skuProductId.value) return
  try {
    const detail = await adminApi.product(skuProductId.value)
    skuRows.value = detail.skus.map((sku) => ({ ...sku }))
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function openSkuDialog(row: ProductListItem) {
  skuProductId.value = row.productId
  skuProductName.value = row.productName
  skuDialogVisible.value = true
  await refreshSkuRows()
}

async function saveSku(row: Sku) {
  if (!skuProductId.value) return
  if (!row.spec.trim()) {
    ElMessage.warning('规格名称不能为空')
    return
  }
  skuSavingId.value = row.skuId
  try {
    await adminApi.updateSku(skuProductId.value, row.skuId, {
      spec: row.spec.trim(),
      price: Number(row.price),
      stock: Number(row.stock),
    })
    ElMessage.success('规格已保存')
    await refreshSkuRows()
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    skuSavingId.value = null
  }
}

async function deleteSku(row: Sku) {
  if (!skuProductId.value) return
  try {
    await ElMessageBox.confirm(
      `确定删除规格「${row.spec}」吗？已有订单、购物车、评价或库存流水的规格不能删除。`,
      '删除规格',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await adminApi.removeSku(skuProductId.value, row.skuId)
    ElMessage.success('规格已删除')
    await refreshSkuRows()
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function addSku() {
  if (!skuProductId.value) return
  if (!newSku.spec.trim()) {
    ElMessage.warning('请输入新规格名称')
    return
  }
  skuAdding.value = true
  try {
    await adminApi.addSku(skuProductId.value, {
      spec: newSku.spec.trim(),
      price: Number(newSku.price),
      stock: Number(newSku.stock),
    })
    ElMessage.success('规格已新增')
    newSku.spec = ''
    newSku.price = 0
    newSku.stock = 0
    await refreshSkuRows()
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    skuAdding.value = false
  }
}

async function refreshImages() {
  if (!imageProductId.value) return
  try {
    const detail = await adminApi.product(imageProductId.value)
    images.value = detail.images
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function openImageDialog(row: ProductListItem) {
  imageProductId.value = row.productId
  imageProductName.value = row.productName
  imageDialogVisible.value = true
  await refreshImages()
}

function chooseFile() {
  fileInputRef.value?.click()
}

async function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || !imageProductId.value) return
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('单张图片不能超过 5 MB')
    return
  }
  uploading.value = true
  try {
    await adminApi.uploadImage(imageProductId.value, file)
    ElMessage.success('图片已上传')
    await refreshImages()
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    uploading.value = false
  }
}

async function makePrimary(image: ProductImage) {
  if (!imageProductId.value) return
  imagePrimaryId.value = image.imageId
  try {
    await adminApi.setPrimaryImage(imageProductId.value, image.imageId)
    ElMessage.success('主图已更新')
    await refreshImages()
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    imagePrimaryId.value = null
  }
}

async function deleteImage(image: ProductImage) {
  if (!imageProductId.value) return
  try {
    await ElMessageBox.confirm('确定删除这张商品图片吗？删除主图后会自动把下一张设为图片主图。', '删除图片', {
      type: 'warning',
    })
  } catch {
    return
  }
  imageRemovingId.value = image.imageId
  try {
    await adminApi.removeImage(imageProductId.value, image.imageId)
    ElMessage.success('图片已删除')
    await refreshImages()
    await loadProducts()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    imageRemovingId.value = null
  }
}

onMounted(async () => {
  await Promise.all([loadCategories(), loadProducts()])
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">PRODUCTS</p>
        <h1>商品管理</h1>
        <p>维护商品、规格、价格、库存和图片；上架商品前台可见，下架商品不在商城展示。</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreateProduct">新增商品</el-button>
    </div>

    <div class="filter-bar surface-card">
      <el-input
        v-model="keyword"
        class="keyword-input"
        placeholder="搜索商品名称或品牌"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-select v-model="categoryFilterId" class="filter-select" @change="search">
        <el-option label="全部分类" :value="0" />
        <el-option
          v-for="option in categoryFilters"
          :key="option.id"
          :label="option.label"
          :value="option.id"
        />
      </el-select>
      <el-select v-model="statusFilter" class="filter-select short" @change="search">
        <el-option label="全部状态" value="" />
        <el-option label="上架中" value="1" />
        <el-option label="已下架" value="0" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <section class="table-panel surface-card">
      <el-table v-loading="loading" :data="products.content" stripe>
        <el-table-column label="图片" width="90">
          <template #default="{ row }">
            <img v-if="row.imageUrl" :src="row.imageUrl" :alt="row.productName" class="table-cover" />
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="商品" min-width="210">
          <template #default="{ row }">
            <div class="product-name-cell">
              <strong>{{ row.productName }}</strong>
              <span>{{ row.brand || '无品牌' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="categoryName" label="分类" width="110" />
        <el-table-column label="价格" width="150">
          <template #default="{ row }">
            <span class="price">¥{{ formatMoney(row.minPrice) }}</span>
            <span v-if="row.maxPrice > row.minPrice" class="price-range">
              ~ ¥{{ formatMoney(row.maxPrice) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="totalStock" label="库存" width="85" />
        <el-table-column label="状态" width="95">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" effect="light" size="small">
              {{ row.status === 1 ? '上架中' : '已下架' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEditProduct(row)">编辑</el-button>
            <el-button link type="primary" @click="openSkuDialog(row)">规格</el-button>
            <el-button link type="primary" @click="openImageDialog(row)">图片</el-button>
            <el-button link type="danger" @click="deleteProduct(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="products.total > 0" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="products.total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </section>

    <el-dialog v-model="formDialogVisible" :title="formTitle" width="720px">
      <el-form label-width="92px" class="product-form">
        <el-form-item label="商品名称" required>
          <el-input v-model="form.productName" maxlength="100" placeholder="请输入商品名称" />
        </el-form-item>
        <el-form-item label="所属分类" required>
          <el-select v-model="form.categoryId" class="full-width" placeholder="请选择二级分类">
            <el-option
              v-for="option in categoryLeaves"
              :key="option.id"
              :label="option.label"
              :value="option.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="品牌">
          <el-input v-model="form.brand" maxlength="50" placeholder="选填" />
        </el-form-item>
        <el-form-item label="商品描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="选填，最多 500 个字符"
          />
        </el-form-item>
        <el-form-item label="上架状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            active-text="上架"
            inactive-text="下架"
          />
        </el-form-item>
      </el-form>

      <div v-if="!editingProductId" class="sku-editor">
        <div class="sku-editor-head">
          <strong>初始规格</strong>
          <el-button text type="primary" :icon="Plus" @click="addFormSku">添加规格</el-button>
        </div>
        <div class="sku-form-row sku-form-head">
          <span>规格名称</span><span>价格（元）</span><span>库存</span><span></span>
        </div>
        <div v-for="(sku, index) in form.skus" :key="index" class="sku-form-row">
          <el-input v-model="sku.spec" maxlength="50" placeholder="例如：黑色/256GB" />
          <el-input-number
            v-model="sku.price"
            :min="0"
            :precision="2"
            :step="1"
            controls-position="right"
          />
          <el-input-number v-model="sku.stock" :min="0" :step="1" controls-position="right" />
          <el-button text type="danger" :disabled="form.skus.length <= 1" @click="removeFormSku(index)">
            删除
          </el-button>
        </div>
        <p class="dialog-note">至少需要一个规格；规格名称不能重复。创建后可在列表中继续维护规格和图片。</p>
      </div>
      <p v-else class="dialog-note">商品基础信息修改后即时生效；规格和图片请使用列表中的“规格”“图片”按钮维护。</p>

      <template #footer>
        <el-button @click="formDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="formSaving" @click="saveProduct">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="skuDialogVisible"
      :title="`规格管理 · ${skuProductName}`"
      width="760px"
    >
      <div class="sku-dialog">
        <div class="sku-dialog-row sku-dialog-head">
          <span>规格名称</span><span>价格（元）</span><span>库存</span><span>操作</span>
        </div>
        <div v-for="row in skuRows" :key="row.skuId" class="sku-dialog-row">
          <el-input v-model="row.spec" maxlength="50" />
          <el-input-number v-model="row.price" :min="0" :precision="2" :step="1" controls-position="right" />
          <el-input-number v-model="row.stock" :min="0" :step="1" controls-position="right" />
          <div class="sku-row-actions">
            <el-button
              type="primary"
              size="small"
              :loading="skuSavingId === row.skuId"
              @click="saveSku(row)"
            >
              保存
            </el-button>
            <el-button size="small" text type="danger" @click="deleteSku(row)">删除</el-button>
          </div>
        </div>
        <div class="sku-dialog-row new-sku-row">
          <el-input v-model="newSku.spec" maxlength="50" placeholder="新规格名称" />
          <el-input-number v-model="newSku.price" :min="0" :precision="2" :step="1" controls-position="right" />
          <el-input-number v-model="newSku.stock" :min="0" :step="1" controls-position="right" />
          <el-button type="primary" plain :loading="skuAdding" @click="addSku">新增规格</el-button>
        </div>
        <p class="dialog-note">
          修改库存会自动产生库存流水；至少保留一个规格；已有订单、购物车、评价或库存流水的规格不能删除。
        </p>
      </div>
    </el-dialog>

    <el-dialog
      v-model="imageDialogVisible"
      :title="`图片管理 · ${imageProductName}`"
      width="780px"
    >
      <div class="image-dialog-head">
        <span>最多 5 张，单张不超过 5MB，支持 JPG / PNG / WebP；第一张可作为轮播封面。</span>
        <div class="image-upload">
          <input
            ref="fileInputRef"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            class="hidden-file"
            @change="onFileChange"
          />
          <el-button
            type="primary"
            :icon="Upload"
            :loading="uploading"
            :disabled="images.length >= 5"
            @click="chooseFile"
          >
            {{ images.length >= 5 ? '已达 5 张上限' : `上传图片（${images.length}/5）` }}
          </el-button>
        </div>
      </div>
      <div v-if="images.length" class="image-grid">
        <article v-for="image in images" :key="image.imageId" class="image-card" :class="{ primary: image.primary }">
          <img :src="image.imageUrl" alt="" />
          <div class="image-card-body">
            <el-tag v-if="image.primary" type="danger" effect="light" size="small" round>主图</el-tag>
            <span v-else class="muted">普通图</span>
            <div class="image-actions">
              <el-button
                v-if="!image.primary"
                link
                type="primary"
                :loading="imagePrimaryId === image.imageId"
                @click="makePrimary(image)"
              >
                设为主图
              </el-button>
              <el-button
                link
                type="danger"
                :loading="imageRemovingId === image.imageId"
                @click="deleteImage(image)"
              >
                删除
              </el-button>
            </div>
          </div>
        </article>
      </div>
      <el-empty v-else description="还没有商品图片" :image-size="90" />
      <p class="dialog-note">上传文件保存在本地 uploads 目录，并通过 /uploads/** 提供访问；演示种子图片在数据库重置后仍可恢复。</p>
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

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;
  margin-bottom: 18px;
}

.keyword-input {
  width: 250px;
}

.filter-select {
  width: 200px;
}

.filter-select.short {
  width: 130px;
}

.table-panel {
  padding: 18px 20px;
}

.table-cover {
  width: 60px;
  height: 45px;
  border-radius: 8px;
  object-fit: cover;
  background: #f2e5d7;
}

.product-name-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.product-name-cell strong {
  color: #3c2a20;
  font-size: 13px;
}

.product-name-cell span {
  color: #a18a77;
  font-size: 11px;
}

.price-range {
  margin-left: 5px;
  color: #a18a77;
  font-size: 11px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}

.full-width {
  width: 100%;
}

.dialog-note {
  margin: 14px 0 0;
  color: #a18a77;
  font-size: 12px;
  line-height: 1.7;
}

.sku-editor {
  margin-top: 8px;
  padding-top: 14px;
  border-top: 1px dashed #e9dbcc;
}

.sku-editor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  color: #584234;
}

.sku-form-row,
.sku-dialog-row {
  display: grid;
  gap: 10px;
  align-items: center;
  margin-bottom: 10px;
}

.sku-form-row {
  grid-template-columns: minmax(0, 1.2fr) 145px 125px 58px;
}

.sku-form-head,
.sku-dialog-head {
  margin-bottom: 6px;
  color: #a18a77;
  font-size: 11px;
}

.sku-dialog {
  display: flex;
  flex-direction: column;
}

.sku-dialog-row {
  grid-template-columns: minmax(0, 1.2fr) 145px 125px 138px;
}

.sku-row-actions {
  display: flex;
  gap: 4px;
}

.new-sku-row {
  padding-top: 12px;
  margin-top: 4px;
  border-top: 1px dashed #e9dbcc;
}

.image-dialog-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 14px;
  border-bottom: 1px dashed #e9dbcc;
  color: #938071;
  font-size: 12px;
}

.image-upload {
  flex-shrink: 0;
}

.hidden-file {
  display: none;
}

.image-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 16px;
}

.image-card {
  overflow: hidden;
  border: 1px solid #eadccc;
  border-radius: 14px;
  background: #fffaf3;
}

.image-card.primary {
  border-color: #d68a70;
  box-shadow: 0 0 0 2px rgba(191, 74, 47, 0.06);
}

.image-card img {
  width: 100%;
  aspect-ratio: 4 / 3;
  object-fit: cover;
  background: #f1e3d4;
}

.image-card-body {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px;
}

.image-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 2px;
}

@media (max-width: 900px) {
  .admin-page-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .image-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
