import type { AxiosResponse } from 'axios'
import http, { type ApiEnvelope } from './http'

export interface User {
  id: number
  username: string
  phone: string | null
  role: number
}

export interface AuthPayload {
  token: string
  tokenType: string
  expiresInSeconds: number
  user: User
}

export interface PageData<T> {
  content: T[]
  total: number
  page: number
  size: number
  totalPages: number
}

export interface CategoryNode {
  id: number
  name: string
  parentId: number
  sortOrder: number
  children: CategoryNode[]
}

export interface Sku {
  skuId: number
  spec: string
  price: number
  stock: number
}

export interface ProductImage {
  imageId: number
  imageUrl: string
  primary: boolean
  sortOrder: number
  createTime: string
}

export interface ReviewView {
  reviewId: number
  username: string
  skuSpec: string
  rating: number
  content: string | null
  createTime: string
}

export interface ProductListItem {
  productId: number
  productName: string
  brand: string | null
  description: string | null
  categoryId: number
  categoryName: string
  status: number
  imageUrl: string | null
  minPrice: number
  maxPrice: number
  rating: number
  reviewCount: number
  totalStock: number
}

export interface ProductDetail {
  productId: number
  productName: string
  brand: string | null
  description: string | null
  categoryId: number
  categoryName: string
  status: number
  skus: Sku[]
  images: ProductImage[]
  rating: number
  reviewCount: number
  reviews: ReviewView[]
}

export interface Address {
  addrId: number
  receiver: string
  phone: string
  detail: string
  isDefault: boolean
}

export interface CartItem {
  cartId: number
  skuId: number
  productId: number
  productName: string
  spec: string
  price: number
  stock: number
  quantity: number
  available: boolean
  imageUrl: string | null
  subtotal: number
}

export interface AvailableCoupon {
  couponId: number
  couponName: string
  threshold: number
  amount: number
  totalCount: number
  remainCount: number
  status: number
  startTime: string
  endTime: string
  claimed: boolean
}

export interface MyCoupon {
  ucId: number
  couponId: number
  couponName: string
  threshold: number
  amount: number
  status: number
  startTime: string
  endTime: string
  getTime: string
}

export interface ClaimResult {
  ucId: number | null
  message: string
}

export interface OrderItem {
  itemId: number
  skuId: number
  productName: string
  spec: string
  price: number
  quantity: number
  subtotal: number
  imageUrl: string | null
  reviewed: boolean
}

export interface OrderSummary {
  orderId: number
  orderNo: string
  status: number
  statusText: string
  totalAmount: number
  discount: number
  payAmount: number
  createTime: string
  payTime: string | null
  items: OrderItem[]
}

export interface PaymentView {
  payId: number
  payNo: string
  payMethod: number
  amount: number
  status: number
  payTime: string | null
}

export interface OrderDetail {
  orderId: number
  orderNo: string
  userId: number
  username: string
  receiverName: string
  receiverPhone: string
  receiverAddr: string
  ucId: number | null
  couponName: string | null
  totalAmount: number
  discount: number
  payAmount: number
  status: number
  statusText: string
  createTime: string
  payTime: string | null
  shipTime: string | null
  completeTime: string | null
  cancelTime: string | null
  refundTime: string | null
  items: OrderItem[]
  payment: PaymentView | null
}

export interface AdminOrderSummary {
  orderId: number
  orderNo: string
  userId: number
  username: string
  status: number
  statusText: string
  payAmount: number
  createTime: string
  payTime: string | null
  receiverName: string
}

export interface AdminCoupon {
  couponId: number
  couponName: string
  threshold: number
  amount: number
  totalCount: number
  remainCount: number
  status: number
  startTime: string
  endTime: string
  claimedCount: number
}

export interface AdminReview {
  reviewId: number
  orderNo: string
  username: string
  productName: string
  skuSpec: string
  rating: number
  content: string | null
  createTime: string
}

export interface StockLog {
  logId: number
  skuId: number
  productName: string
  spec: string
  changeCount: number
  changeType: number
  orderId: number | null
  orderNo: string | null
  createTime: string
}

export interface TopProduct {
  productId: number
  productName: string
  unitsSold: number
  salesAmount: number
}

export interface RepurchaseReport {
  totalCustomers: number
  repeatCustomers: number
  repurchaseRate: number
}

export interface SalesPoint {
  period: string
  amount: number
  cumulativeAmount: number
}

export type QueryParams = Record<string, string | number | undefined | null>

function clean(params?: QueryParams): QueryParams | undefined {
  if (!params) return undefined
  return Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== ''),
  ) as QueryParams
}

async function unwrap<T>(request: Promise<AxiosResponse<ApiEnvelope<T>>>): Promise<T> {
  const response = await request
  return response.data.data
}

export const authApi = {
  login: (data: { username: string; password: string }) =>
    unwrap<AuthPayload>(http.post('/auth/login', data)),
  register: (data: { username: string; password: string; phone?: string }) =>
    unwrap<AuthPayload>(http.post('/auth/register', data)),
  me: () => unwrap<User>(http.get('/auth/me')),
  updateProfile: (data: { phone?: string }) => unwrap<User>(http.patch('/auth/me', data)),
  changePassword: (data: { currentPassword: string; newPassword: string }) =>
    unwrap<void>(http.post('/auth/change-password', data)),
}

export const catalogApi = {
  categories: () => unwrap<CategoryNode[]>(http.get('/categories')),
  products: (params?: QueryParams) =>
    unwrap<PageData<ProductListItem>>(http.get('/products', { params: clean(params) })),
  product: (productId: number) => unwrap<ProductDetail>(http.get(`/products/${productId}`)),
}

export const addressApi = {
  list: () => unwrap<Address[]>(http.get('/addresses')),
  create: (data: { receiver: string; phone: string; detail: string; isDefault: boolean }) =>
    unwrap<Address>(http.post('/addresses', data)),
  update: (
    addressId: number,
    data: { receiver: string; phone: string; detail: string; isDefault: boolean },
  ) => unwrap<Address>(http.put(`/addresses/${addressId}`, data)),
  remove: (addressId: number) => unwrap<void>(http.delete(`/addresses/${addressId}`)),
  setDefault: (addressId: number) =>
    unwrap<Address>(http.put(`/addresses/${addressId}/default`)),
}

export const cartApi = {
  list: () => unwrap<CartItem[]>(http.get('/cart')),
  add: (skuId: number, quantity: number) =>
    unwrap<CartItem[]>(http.post('/cart/items', { skuId, quantity })),
  update: (cartId: number, quantity: number) =>
    unwrap<CartItem[]>(http.put(`/cart/items/${cartId}`, { quantity })),
  remove: (cartId: number) => unwrap<CartItem[]>(http.delete(`/cart/items/${cartId}`)),
  clear: () => unwrap<CartItem[]>(http.delete('/cart')),
}

export const couponApi = {
  available: () => unwrap<AvailableCoupon[]>(http.get('/coupons/available')),
  my: () => unwrap<MyCoupon[]>(http.get('/coupons/my')),
  claim: (couponId: number) =>
    unwrap<ClaimResult>(http.post(`/coupons/${couponId}/claim`)),
  adminList: (params?: QueryParams) =>
    unwrap<PageData<AdminCoupon>>(http.get('/admin/coupons', { params: clean(params) })),
  create: (data: Record<string, unknown>) =>
    unwrap<AdminCoupon>(http.post('/admin/coupons', data)),
  update: (couponId: number, data: Record<string, unknown>) =>
    unwrap<AdminCoupon>(http.put(`/admin/coupons/${couponId}`, data)),
  remove: (couponId: number) => unwrap<void>(http.delete(`/admin/coupons/${couponId}`)),
}

export const orderApi = {
  list: (params?: QueryParams) =>
    unwrap<PageData<OrderSummary>>(http.get('/orders', { params: clean(params) })),
  place: (data: {
    addressId: number
    ucId: number | null
    items: Array<{ skuId: number; quantity: number }>
  }) => unwrap<{ orderId: number; orderNo: string; message: string; payAmount: number; status: number }>(
    http.post('/orders', data),
  ),
  detail: (orderId: number) => unwrap<OrderDetail>(http.get(`/orders/${orderId}`)),
  pay: (orderId: number, payMethod: number) =>
    unwrap<OrderDetail>(http.post(`/orders/${orderId}/pay`, { payMethod })),
  cancel: (orderId: number) => unwrap<OrderDetail>(http.post(`/orders/${orderId}/cancel`)),
  confirm: (orderId: number) => unwrap<OrderDetail>(http.post(`/orders/${orderId}/confirm`)),
  review: (orderId: number, data: { skuId: number; rating: number; content?: string }) =>
    unwrap<number>(http.post(`/orders/${orderId}/reviews`, data)),
  adminList: (params?: QueryParams) =>
    unwrap<PageData<AdminOrderSummary>>(http.get('/admin/orders', { params: clean(params) })),
  adminDetail: (orderId: number) =>
    unwrap<OrderDetail>(http.get(`/admin/orders/${orderId}`)),
  ship: (orderId: number) => unwrap<OrderDetail>(http.post(`/admin/orders/${orderId}/ship`)),
}

export const adminApi = {
  createCategory: (data: { name: string; parentId: number; sortOrder: number }) =>
    unwrap<CategoryNode>(http.post('/admin/categories', data)),
  updateCategory: (categoryId: number, data: { name: string; sortOrder: number }) =>
    unwrap<CategoryNode>(http.put(`/admin/categories/${categoryId}`, data)),
  removeCategory: (categoryId: number) =>
    unwrap<void>(http.delete(`/admin/categories/${categoryId}`)),
  products: (params?: QueryParams) =>
    unwrap<PageData<ProductListItem>>(http.get('/admin/products', { params: clean(params) })),
  product: (productId: number) =>
    unwrap<ProductDetail>(http.get(`/admin/products/${productId}`)),
  createProduct: (data: Record<string, unknown>) =>
    unwrap<ProductDetail>(http.post('/admin/products', data)),
  updateProduct: (productId: number, data: Record<string, unknown>) =>
    unwrap<ProductDetail>(http.put(`/admin/products/${productId}`, data)),
  removeProduct: (productId: number) =>
    unwrap<void>(http.delete(`/admin/products/${productId}`)),
  addSku: (productId: number, data: { spec: string; price: number; stock: number }) =>
    unwrap<Sku>(http.post(`/admin/products/${productId}/skus`, data)),
  updateSku: (productId: number, skuId: number, data: { spec: string; price: number; stock: number }) =>
    unwrap<Sku>(http.put(`/admin/products/${productId}/skus/${skuId}`, data)),
  removeSku: (productId: number, skuId: number) =>
    unwrap<void>(http.delete(`/admin/products/${productId}/skus/${skuId}`)),
  uploadImage: (productId: number, file: File) => {
    const formData = new FormData()
    formData.append('file', file)
    return unwrap<ProductImage>(http.post(`/admin/products/${productId}/images`, formData))
  },
  setPrimaryImage: (productId: number, imageId: number) =>
    unwrap<ProductImage[]>(http.put(`/admin/products/${productId}/images/${imageId}/primary`)),
  removeImage: (productId: number, imageId: number) =>
    unwrap<ProductImage[]>(http.delete(`/admin/products/${productId}/images/${imageId}`)),
  reviews: (params?: QueryParams) =>
    unwrap<PageData<AdminReview>>(http.get('/admin/reviews', { params: clean(params) })),
  stockLogs: (params?: QueryParams) =>
    unwrap<PageData<StockLog>>(http.get('/admin/stock-logs', { params: clean(params) })),
  topProducts: (params?: QueryParams) =>
    unwrap<TopProduct[]>(http.get('/admin/reports/top-products', { params: clean(params) })),
  repurchase: (params?: QueryParams) =>
    unwrap<RepurchaseReport>(http.get('/admin/reports/repurchase', { params: clean(params) })),
  sales: (params?: QueryParams) =>
    unwrap<SalesPoint[]>(http.get('/admin/reports/sales', { params: clean(params) })),
}
