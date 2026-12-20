import dayjs from 'dayjs'
import type { CategoryNode } from '../api'

export function formatDateTime(value?: string | null): string {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '—'
}

export function formatDate(value?: string | null): string {
  return value ? dayjs(value).format('YYYY-MM-DD') : '—'
}

export function formatMoney(value?: number | string | null): string {
  return Number(value ?? 0).toFixed(2)
}

export const orderStatusOptions = [
  { value: '', label: '全部订单' },
  { value: 1, label: '待支付' },
  { value: 2, label: '已支付' },
  { value: 3, label: '已发货' },
  { value: 4, label: '已完成' },
  { value: 5, label: '已取消' },
  { value: 6, label: '已退款' },
]

export function orderStatusText(status: number): string {
  return orderStatusOptions.find((option) => option.value === status)?.label ?? '未知'
}

export type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

export function orderStatusTagType(status: number): TagType {
  switch (status) {
    case 1:
      return 'warning'
    case 2:
      return 'primary'
    case 3:
      return 'success'
    case 4:
      return 'success'
    case 6:
      return 'danger'
    default:
      return 'info'
  }
}

export function couponStatusText(status: number): string {
  if (status === 1) return '已使用'
  if (status === 2) return '已过期'
  return '未使用'
}

export function couponStatusTagType(status: number): TagType {
  if (status === 1) return 'info'
  if (status === 2) return 'danger'
  return 'success'
}

export function payMethodText(method?: number | null): string {
  switch (method) {
    case 1:
      return '微信支付'
    case 2:
      return '支付宝'
    case 3:
      return '余额支付'
    default:
      return '—'
  }
}

export function stockChangeText(type: number): string {
  return type === 1 ? '扣减' : '回补 / 补货'
}

export interface CategoryOption {
  id: number
  name: string
  parentId: number
  label: string
}

export function categoryFilterOptions(tree: CategoryNode[]): CategoryOption[] {
  const options: CategoryOption[] = []
  for (const root of tree) {
    options.push({ id: root.id, name: root.name, parentId: 0, label: root.name })
    for (const child of root.children) {
      options.push({
        id: child.id,
        name: child.name,
        parentId: root.id,
        label: `${root.name} / ${child.name}`,
      })
    }
  }
  return options
}

export function leafCategoryOptions(tree: CategoryNode[]): CategoryOption[] {
  const options: CategoryOption[] = []
  for (const root of tree) {
    for (const child of root.children) {
      options.push({
        id: child.id,
        name: child.name,
        parentId: root.id,
        label: `${root.name} / ${child.name}`,
      })
    }
  }
  return options
}

