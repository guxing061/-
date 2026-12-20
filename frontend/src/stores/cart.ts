import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { cartApi, type CartItem } from '../api'

const SELECTED_KEY = 'shopping_cart_selected'

function readSelected(): number[] {
  try {
    const parsed = JSON.parse(localStorage.getItem(SELECTED_KEY) ?? '[]') as unknown
    return Array.isArray(parsed) ? parsed.filter((id): id is number => typeof id === 'number') : []
  } catch {
    return []
  }
}

export const useCartStore = defineStore('cart', () => {
  const items = ref<CartItem[]>([])
  const selectedIds = ref<number[]>(readSelected())
  const loaded = ref(false)

  const count = computed(() => items.value.reduce((sum, item) => sum + item.quantity, 0))
  const selectedItems = computed(() =>
    items.value.filter((item) => item.available && selectedIds.value.includes(item.cartId)),
  )
  const selectedQuantity = computed(() =>
    selectedItems.value.reduce((sum, item) => sum + item.quantity, 0),
  )
  const selectedTotal = computed(() =>
    selectedItems.value.reduce((sum, item) => sum + item.subtotal, 0),
  )

  function persistSelection() {
    localStorage.setItem(SELECTED_KEY, JSON.stringify(selectedIds.value))
  }

  function applyItems(list: CartItem[]) {
    items.value = list
    const validIds = new Set(list.filter((item) => item.available).map((item) => item.cartId))
    selectedIds.value = selectedIds.value.filter((id) => validIds.has(id))
    persistSelection()
    loaded.value = true
  }

  async function loadCart() {
    applyItems(await cartApi.list())
  }

  async function addItem(skuId: number, quantity: number) {
    applyItems(await cartApi.add(skuId, quantity))
  }

  async function updateItem(cartId: number, quantity: number) {
    applyItems(await cartApi.update(cartId, quantity))
  }

  async function removeItem(cartId: number) {
    applyItems(await cartApi.remove(cartId))
  }

  async function clearCart() {
    applyItems(await cartApi.clear())
    selectedIds.value = []
    persistSelection()
  }

  function toggleSelected(cartId: number, selected: boolean) {
    if (selected) {
      if (!selectedIds.value.includes(cartId)) selectedIds.value.push(cartId)
    } else {
      selectedIds.value = selectedIds.value.filter((id) => id !== cartId)
    }
    persistSelection()
  }

  function selectAll(selected: boolean) {
    selectedIds.value = selected
      ? items.value.filter((item) => item.available).map((item) => item.cartId)
      : []
    persistSelection()
  }

  function clearSelection() {
    selectedIds.value = []
    persistSelection()
  }

  function clearLocal() {
    items.value = []
    selectedIds.value = []
    loaded.value = false
    persistSelection()
  }

  return {
    items,
    selectedIds,
    loaded,
    count,
    selectedItems,
    selectedQuantity,
    selectedTotal,
    loadCart,
    addItem,
    updateItem,
    removeItem,
    clearCart,
    toggleSelected,
    selectAll,
    clearSelection,
    clearLocal,
  }
})
