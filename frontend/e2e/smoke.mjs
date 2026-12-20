import { chromium } from 'playwright-core'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const BASE = (process.env.FRONTEND_URL || 'http://127.0.0.1:5173').replace(/\/$/, '')
const __dirname = path.dirname(fileURLToPath(import.meta.url))
const screenshotDir = path.resolve(
  process.env.E2E_SCREENSHOT_DIR || path.join(__dirname, 'artifacts'),
)
fs.mkdirSync(screenshotDir, { recursive: true })

const browserCandidates = [
  process.env.CHROME_PATH,
  'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe',
  'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
  'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
  '/usr/bin/google-chrome',
  '/usr/bin/chromium',
]
const executablePath = browserCandidates.find((candidate) => candidate && fs.existsSync(candidate))
if (!executablePath) {
  throw new Error('未找到可用于测试的 Chrome/Edge。请通过 CHROME_PATH 指定浏览器路径。')
}

const consoleErrors = []
const username = 'p5e2e' + Date.now().toString().slice(-10)
const password = 'E2ePass123!'

const browser = await chromium.launch({
  executablePath,
  headless: true,
  args: ['--no-sandbox', '--disable-gpu', '--lang=zh-CN'],
})

async function attachLogging(page, label) {
  page.on('console', (message) => {
    if (message.type() === 'error') {
      consoleErrors.push(`[${label}] console: ${message.text()}`)
    }
  })
  page.on('pageerror', (error) => {
    consoleErrors.push(`[${label}] pageerror: ${error.message}`)
  })
  page.on('response', (response) => {
    if (response.status() >= 400) {
      consoleErrors.push(`[${label}] HTTP ${response.status()}: ${response.url()}`)
    }
  })
}

let partyPage
let adminPage

try {
  const partyContext = await browser.newContext({
    viewport: { width: 1440, height: 1050 },
    locale: 'zh-CN',
  })
  partyPage = await partyContext.newPage()
  await attachLogging(partyPage, 'party')

  console.log('STEP 1: home page')
  await partyPage.goto(BASE + '/', { waitUntil: 'networkidle' })
  const heroTitle = await partyPage.locator('h1').first().innerText()
  if (!heroTitle.includes('日常')) throw new Error(`Unexpected home title: ${heroTitle}`)
  const cardCount = await partyPage.locator('article.product-card').count()
  if (cardCount < 6) throw new Error(`Expected products on home page, found ${cardCount}`)
  await partyPage.screenshot({ path: path.join(screenshotDir, '01-home.png'), fullPage: true })
  console.log('  cards:', cardCount)

  console.log('STEP 2: catalog search and detail')
  await partyPage.goto(BASE + '/products', { waitUntil: 'networkidle' })
  await partyPage.getByPlaceholder('搜索商品名称或品牌').fill('耳机')
  await Promise.all([
    partyPage.waitForResponse(
      (response) =>
        response.url().includes('/api/products') &&
        response.url().includes('keyword=') &&
        response.status() === 200,
    ),
    partyPage.getByRole('button', { name: '搜索', exact: true }).click(),
  ])
  await partyPage.waitForFunction(() => document.querySelectorAll('article.product-card').length === 1)
  await partyPage.locator('article.product-card a').first().click()
  await partyPage.getByRole('button', { name: '加入购物车' }).waitFor()
  const detailTitle = await partyPage.locator('h1').first().innerText()
  if (!detailTitle.includes('耳机')) throw new Error(`Unexpected detail title: ${detailTitle}`)
  console.log('  detail:', detailTitle)

  console.log('STEP 3: protected route redirects')
  await partyPage.goto(BASE + '/cart', { waitUntil: 'networkidle' })
  await partyPage.waitForURL((url) => url.pathname === '/login')

  console.log('STEP 4: register buyer')
  await partyPage.goto(BASE + '/register', { waitUntil: 'networkidle' })
  await partyPage.getByPlaceholder('用户名（3 个字符以上）').fill(username)
  await partyPage.getByPlaceholder('手机号（可选）').fill('13900008888')
  await partyPage.getByPlaceholder('密码（6-64 个字符）').fill(password)
  await partyPage.getByPlaceholder('再次输入密码').fill(password)
  await partyPage.getByRole('button', { name: '注册并登录' }).click()
  await partyPage.waitForURL((url) => url.pathname === '/')
  await partyPage.locator('.user-name').waitFor()
  console.log('  registered:', username)

  console.log('STEP 5: add address')
  await partyPage.goto(BASE + '/profile', { waitUntil: 'networkidle' })
  await partyPage.getByRole('heading', { name: '个人中心' }).waitFor()
  await partyPage.getByRole('button', { name: '新增地址' }).click()
  await partyPage.getByPlaceholder('请输入收货人姓名').fill('阶段五测试')
  await partyPage.getByPlaceholder('请输入 11 位手机号').fill('13900008888')
  await partyPage.getByPlaceholder('省、市、区、街道及门牌号').fill('上海市浦东新区测试路 88 号')
  await partyPage.getByRole('button', { name: '保存地址' }).click()
  await partyPage.getByText('上海市浦东新区测试路 88 号').waitFor()

  console.log('STEP 6: claim coupon')
  await partyPage.goto(BASE + '/coupons', { waitUntil: 'networkidle' })
  await partyPage.getByRole('heading', { name: '优惠券' }).waitFor()
  await partyPage.getByRole('button', { name: '立即领取' }).first().click()
  await partyPage.getByText('领取成功').first().waitFor()
  await partyPage.getByRole('button', { name: '已领取' }).first().waitFor()
  await partyPage.screenshot({ path: path.join(screenshotDir, '02-coupons.png'), fullPage: true })

  console.log('STEP 7: cart, coupon checkout and payment')
  await partyPage.goto(BASE + '/products/1', { waitUntil: 'networkidle' })
  await partyPage.getByRole('button', { name: '加入购物车' }).click()
  await partyPage.getByText('已加入购物车').first().waitFor()
  await partyPage.locator('.cart-link').click()
  await partyPage.waitForURL('**/cart')
  await partyPage.locator('.cart-item').first().waitFor()
  await partyPage.locator('.cart-list-head .el-checkbox').click()
  await partyPage.getByRole('button', { name: '去结算' }).click()
  await partyPage.waitForURL('**/checkout')
  await partyPage.getByRole('heading', { name: '确认订单' }).waitFor()
  await partyPage.locator('.coupon-select').click()
  await partyPage.locator('.el-select-dropdown__item').filter({ hasText: '减' }).first().click()
  await partyPage.screenshot({ path: path.join(screenshotDir, '03-checkout.png'), fullPage: true })
  await partyPage.getByRole('button', { name: '提交订单' }).click()
  await partyPage.waitForURL('**/orders?pay=*')
  await partyPage.getByRole('button', { name: /确认支付/ }).click()
  await partyPage.getByText('支付成功').first().waitFor()
  await partyPage.locator('.order-card').first().waitFor()
  const orderNo = await partyPage.locator('.order-ident strong').first().innerText()
  console.log('  order:', orderNo)
  await partyPage.screenshot({ path: path.join(screenshotDir, '04-orders-paid.png'), fullPage: true })

  console.log('STEP 8: admin pages, charts and shipping')
  const adminContext = await browser.newContext({
    viewport: { width: 1440, height: 1050 },
    locale: 'zh-CN',
  })
  adminPage = await adminContext.newPage()
  await attachLogging(adminPage, 'admin')
  await adminPage.goto(BASE + '/login', { waitUntil: 'networkidle' })
  await adminPage.getByPlaceholder('请输入用户名').fill('admin')
  await adminPage.getByPlaceholder('请输入密码').fill('123456')
  await adminPage.getByRole('button', { name: '登录', exact: true }).click()
  await adminPage.waitForURL('**/admin')
  await adminPage.locator('h1').filter({ hasText: '数据看板' }).waitFor()
  await adminPage.waitForTimeout(1800)
  const canvases = await adminPage.locator('canvas').count()
  const chartsPainted = await adminPage.evaluate(() => {
    const elements = Array.from(document.querySelectorAll('canvas'))
    return elements.length >= 2 && elements.every((canvas) => {
      const context = canvas.getContext('2d')
      if (!context) return false
      const pixels = context.getImageData(0, 0, canvas.width, canvas.height).data
      let visible = 0
      for (let index = 3; index < pixels.length; index += 4) {
        if (pixels[index] > 0) visible += 1
      }
      return visible > 1000
    })
  })
  if (canvases < 2 || !chartsPainted) throw new Error('Admin dashboard charts did not render')
  await adminPage.screenshot({ path: path.join(screenshotDir, '05-admin-dashboard.png'), fullPage: true })

  const adminPages = [
    ['/admin/products', '商品管理'],
    ['/admin/categories', '分类管理'],
    ['/admin/coupons', '优惠券管理'],
    ['/admin/reviews', '评价查看'],
    ['/admin/stock-logs', '库存流水'],
  ]
  for (const [adminPath, heading] of adminPages) {
    await adminPage.goto(BASE + adminPath, { waitUntil: 'networkidle' })
    await adminPage.locator('h1').filter({ hasText: heading }).waitFor()
    const rows = await adminPage.locator('.el-table__row').count()
    if (rows < 1) throw new Error(`No rows on ${adminPath}`)
    console.log(`  ${adminPath}: ${rows} rows`)
  }

  await adminPage.goto(BASE + '/admin/orders', { waitUntil: 'networkidle' })
  await adminPage.getByPlaceholder('订单号').fill(orderNo)
  await adminPage.getByRole('button', { name: '查询', exact: true }).click()
  const orderRow = adminPage.locator('.el-table__row').filter({ hasText: orderNo })
  await orderRow.waitFor()
  await orderRow.getByRole('button', { name: '发货', exact: true }).click()
  await adminPage.locator('.el-message-box__btns .el-button--primary').click()
  await adminPage.getByText('订单已发货').first().waitFor()
  await adminPage.screenshot({ path: path.join(screenshotDir, '06-admin-orders.png'), fullPage: true })

  console.log('STEP 9: buyer confirms delivery, reviews, and respects admin guard')
  await partyPage.goto(BASE + '/orders', { waitUntil: 'networkidle' })
  const buyerOrder = partyPage.locator('.order-card').filter({ hasText: orderNo })
  await buyerOrder.getByRole('button', { name: '确认收货' }).click()
  await partyPage.locator('.el-message-box__btns .el-button--primary').click()
  await partyPage.getByText('确认收货成功').first().waitFor()
  await buyerOrder.getByRole('button', { name: '评价商品' }).first().click()
  await partyPage.getByPlaceholder('说说你的使用感受（选填）').fill('阶段五浏览器测试：下单、支付、发货、确认收货和评价全流程通过。')
  await partyPage.getByRole('button', { name: '提交评价' }).click()
  await partyPage.getByText('评价成功').first().waitFor()
  await buyerOrder.getByText('已评价').first().waitFor()
  await partyPage.screenshot({ path: path.join(screenshotDir, '07-order-reviewed.png'), fullPage: true })
  await partyPage.goto(BASE + '/admin', { waitUntil: 'networkidle' })
  await partyPage.waitForURL((url) => url.pathname === '/')

  console.log('STEP 10: browser console check')
  if (consoleErrors.length > 0) {
    throw new Error('Browser console errors:\n' + consoleErrors.join('\n'))
  }
  console.log('E2E_RESULT: all browser checks passed')
} catch (error) {
  console.error('E2E_RESULT: FAILED')
  console.error(error.stack || error.message)
  for (const [name, page] of [['party', partyPage], ['admin', adminPage]]) {
    if (page) {
      await page.screenshot({ path: path.join(screenshotDir, `error-${name}.png`), fullPage: true }).catch(() => {})
    }
  }
  if (consoleErrors.length > 0) {
    console.error('Collected console errors:\n' + consoleErrors.join('\n'))
  }
  process.exitCode = 1
} finally {
  await browser.close()
}
