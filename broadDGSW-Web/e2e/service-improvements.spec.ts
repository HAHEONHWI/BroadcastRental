import { expect, test, type Page } from '@playwright/test'

const USER = { id: 7, loginId: 'review-user', name: '테스트', email: null, role: 'ADMIN', departmentId: null, departmentName: null, position: null, passwordTemporary: false }
const EQUIPMENT = { id: 9, assetNo: 'EQ-9', name: '예약 테스트 카메라', category: '카메라', categoryId: 1, location: '방송실', locationId: 1, qty: 1, avail: 0, rented: 1, status: 'RENTED', model: '테스트 모델', maker: '테스트' }
const SUMMARY = { itemCount: 0, totalUnits: 0, availableUnits: 0, rentedUnits: 0, overdueCount: 0, repairUnits: 0, repairItemCount: 0 }
const rental = (id: number) => ({ id, rentalNo: `R-TEST-${id}`, type: 'NORMAL', status: 'RETURNED', start: '2026-10-20', end: '2026-10-21', purpose: '테스트', items: [{ equipmentId: 9, equipmentName: EQUIPMENT.name, category: '카메라', qty: 1 }], userId: USER.id, userName: USER.name, userLoginId: USER.loginId, departmentName: null, needsPostApproval: false, approvals: [], createdAt: '2026-10-19T00:00:00Z' })

async function portal(page: Page) {
  const state = { summaryError: false, equipmentError: false, urgentAllowed: false }
  await page.route((url) => url.pathname.startsWith('/api/'), async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname
    const reply = (body: unknown, status = 200) => route.fulfill({ status, json: body, headers: { 'set-cookie': 'XSRF-TOKEN=test; Path=/; SameSite=Lax' } })
    if (path === '/api/me') return reply({ ...USER, departmentId: 7, departmentName: '방송부', urgentRentalAllowed: state.urgentAllowed })
    if (path === '/api/admin/departments/7/urgent-rental' && route.request().method() === 'PUT') {
      const body: { allowed: boolean } = route.request().postDataJSON()
      state.urgentAllowed = body.allowed
      return route.fulfill({ status: 204 })
    }
    if (path === '/api/admin/departments') return reply([{ id: 7, name: '방송부', sortOrder: 1, userCount: 1, urgentRentalAllowed: state.urgentAllowed, approvers: [], children: [] }])
    if (path === '/api/home/summary') return state.summaryError ? reply({ code: 'UNAVAILABLE', detail: '현황 조회 실패' }, 503) : reply(SUMMARY)
    if (path === '/api/equipments') {
      if (state.equipmentError) return reply({ code: 'UNAVAILABLE', detail: '장비 조회 실패' }, 503)
      return reply(url.searchParams.has('from') ? [{ ...EQUIPMENT, avail: 1, rented: 0, status: 'AVAILABLE' }] : [EQUIPMENT])
    }
    if (path === '/api/equipments/9') return reply(EQUIPMENT)
    if (path === '/api/equipments/schedule') return reply({ from: '2026-11-11', days: 14, rows: [] })
    if (path === '/api/reservations/me' || path === '/api/admin/reservations') {
      const size = path === '/api/reservations/me' ? 100 : 200
      const pageNumber = Number(url.searchParams.get('page') ?? 0)
      if (url.searchParams.get('status') === 'OVERDUE') return reply({ content: [{ ...rental(999), status: 'OVERDUE' }], page: 0, size, totalElements: 1, totalPages: 1 })
      const content = pageNumber === 0 ? Array.from({ length: size }, (_, i) => rental(i + 1)) : [rental(999)]
      return reply({ content, page: pageNumber, size, totalElements: size + 1, totalPages: 2 })
    }
    if (path === '/api/admin/reservations/summary') return reply({ requested: 0, approved: 0, checkedOut: 0, returnRequested: 0, overdue: 0 })
    if (path === '/api/notices') return reply({ content: [], page: 0, size: 50, totalElements: 0, totalPages: 0 })
    return reply([])
  })
  return state
}

test('currently rented equipment remains reservable for a future period', async ({ page }, testInfo) => {
  await portal(page)
  await page.goto('/equipment/9')
  await page.screenshot({ path: testInfo.outputPath('equipment-detail.png'), fullPage: true })

  const reserve = page.getByRole('button', { name: /이 장비 대여신청|^대여신청$/ })
  await expect(reserve).toBeEnabled()
  await reserve.click()

  await expect(page.getByLabel('대여 시작일')).toBeVisible()
  await expect(page.getByLabel('반납 예정일')).toBeVisible()
  await expect(page.getByRole('complementary').getByText(EQUIPMENT.name)).toBeVisible()
  await expect(page.getByRole('button', { name: '신청서 작성', exact: true })).toBeEnabled()
  await page.screenshot({ path: testInfo.outputPath('rental-period.png'), fullPage: true })
})

test('changing the rental period clears selected equipment and reloads availability', async ({ page }) => {
  await portal(page)
  await page.goto('/rent?add=9')
  await expect(page.getByRole('button', { name: '신청서 작성', exact: true })).toBeEnabled()
  const start = await page.getByLabel('대여 시작일').inputValue()
  const reloaded = page.waitForRequest((request) => {
    const url = new URL(request.url())
    return url.pathname === '/api/equipments' && url.searchParams.get('from') === start && url.searchParams.get('to') === start
  })

  await page.getByLabel('반납 예정일').fill(start)

  await reloaded
  await expect(page.getByRole('button', { name: '신청서 작성', exact: true })).toBeDisabled()
  await expect(page.getByRole('complementary').getByText(EQUIPMENT.name)).toHaveCount(0)
  await expect(page.getByRole('button', { name: '담기', exact: true })).toBeVisible()
})

test('personal rental history can load records after the first 100', async ({ page }) => {
  await portal(page)
  await page.goto('/my?tab=rent')
  await expect(page.getByText(/R-TEST-100 ·/)).toBeVisible()
  await expect(page.getByText(/R-TEST-999 ·/)).toHaveCount(0)

  await page.getByRole('button', { name: '대여 내역 더 보기', exact: true }).click()

  await expect(page.getByText(/R-TEST-999 ·/)).toBeVisible()
  await expect(page.getByRole('button', { name: '대여 내역 더 보기', exact: true })).toHaveCount(0)
})

test('administrator rental history can load records after the first 200', async ({ page }) => {
  await portal(page)
  await page.goto('/admin/rentals?tab=history')
  await expect(page.getByRole('row').filter({ hasText: 'R-TEST-200' })).toBeVisible()

  await page.getByRole('button', { name: '대여 내역 더 보기', exact: true }).click()

  await expect(page.getByRole('row').filter({ hasText: 'R-TEST-999' })).toBeVisible()
})

test('personal status filters find matching records outside the first page', async ({ page }) => {
  await portal(page)
  await page.goto('/my?tab=rent')
  await expect(page.getByText(/R-TEST-100 ·/)).toBeVisible()

  await page.getByRole('button', { name: '연체', exact: true }).click()

  await expect(page.getByText(/R-TEST-999 ·/)).toBeVisible()
  await expect(page.getByText(/R-TEST-100 ·/)).toHaveCount(0)
  await expect(page.getByRole('button', { name: '대여 내역 더 보기', exact: true })).toHaveCount(0)
})

test('home distinguishes loading and failure from a genuine zero inventory', async ({ page }, testInfo) => {
  const state = await portal(page)
  state.summaryError = true
  let release = () => {}
  const pending = new Promise<void>((resolve) => { release = resolve })
  await page.route('**/api/home/summary', async (route) => { await pending; await route.fallback() })
  try {
    await page.goto('/')
    const section = page.locator('section').filter({ has: page.getByRole('heading', { name: '장비 현황', exact: true }) })
    await page.screenshot({ path: testInfo.outputPath('home-loading.png'), fullPage: true })
    await expect(section.getByRole('status')).toContainText('불러오는 중')
    await expect(section.getByText('0', { exact: true })).toHaveCount(0)

    release()
    await expect(section.getByRole('alert')).toContainText('현황 조회 실패')
    await expect(section.getByText('0', { exact: true })).toHaveCount(0)
    state.summaryError = false
    await section.getByRole('button', { name: '다시 시도', exact: true }).click()

    await expect(section.getByText('0', { exact: true })).toHaveCount(4)
    await expect(section.getByRole('alert')).toHaveCount(0)
  } finally {
    release()
  }
})

test('equipment failure offers retry instead of claiming the inventory is empty', async ({ page }) => {
  const state = await portal(page)
  state.equipmentError = true
  await page.goto('/equipment')

  await expect(page.getByRole('alert')).toContainText('장비 조회 실패')
  await expect(page.getByText('조건에 맞는 장비가 없습니다.')).toHaveCount(0)
  state.equipmentError = false
  await page.getByRole('button', { name: '다시 시도', exact: true }).click()

  await expect(page.getByText(EQUIPMENT.name, { exact: true })).toBeVisible()
})

test('urgent rentals are hidden until the department is explicitly allowed', async ({ page }) => {
  await portal(page)
  await page.goto('/rent')

  await expect(page.getByRole('radio', { name: /긴급대여/ })).toHaveCount(0)
  await expect(page.getByRole('radio', { name: /일반대여/ })).toBeEnabled()
})

test('administrators can enable and revoke urgent rentals for a department', async ({ page }, testInfo) => {
  await portal(page)
  await page.goto('/admin/system?tab=org')
  const setting = page.getByRole('switch', { name: '방송부 긴급대여 허용', exact: true })
  await expect(setting).not.toBeChecked()

  await setting.click()

  await expect(setting).toBeChecked()
  await page.screenshot({ path: testInfo.outputPath('urgent-department-setting.png'), fullPage: true })
  await page.goto('/rent')
  await expect(page.getByRole('radio', { name: /긴급대여/ })).toBeVisible()
  await page.getByRole('radio', { name: /긴급대여/ }).click()
  await expect(page.getByRole('radio', { name: /긴급대여/ })).toHaveAttribute('aria-checked', 'true')

  await page.goto('/admin/system?tab=org')
  await setting.click()
  await expect(setting).not.toBeChecked()
  await page.goto('/rent')
  await expect(page.getByRole('radio', { name: /긴급대여/ })).toHaveCount(0)
})

test('reentering the rental page refreshes a changed department permission', async ({ page }) => {
  const state = await portal(page)
  await page.goto('/rent')
  await expect(page.getByRole('radio', { name: /긴급대여/ })).toHaveCount(0)
  await page.getByRole('link', { name: '장비조회', exact: true }).click()
  state.urgentAllowed = true

  await page.getByRole('link', { name: '대여요청', exact: true }).click()

  await expect(page.getByRole('radio', { name: /긴급대여/ })).toBeVisible()
})
