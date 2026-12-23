import { expect, test, type Page } from '@playwright/test'

const FIRST = { id: 1, loginId: 'first-user', name: '이전사용자', email: 'first@example.test', role: 'USER', departmentId: null, departmentName: null, position: null, passwordTemporary: false } as const
const SECOND = { ...FIRST, id: 2, loginId: 'second-user', name: '다음사용자', email: 'second@example.test' } as const
const PRIVATE_RENTAL = { id: 91, rentalNo: 'R-2610-SECRET', type: 'NORMAL', status: 'RETURNED', start: '2026-10-20', end: '2026-10-21', purpose: 'private', items: [{ equipmentId: 9, assetNo: 'EQ-A', equipmentName: '이전 사용자 장비', category: '카메라', qty: 1 }] } as const

function gate() {
  let resolve = () => {}
  const wait = new Promise<void>((done) => { resolve = done })
  return { wait, release: () => resolve() }
}

async function portal(page: Page, admin = false) {
  const state: { account: 'first' | 'second'; expired: boolean; holdProfile: boolean } = { account: 'first', expired: false, holdProfile: false }
  const rentals = gate()
  const profile = gate()
  const csv = gate()
  await page.route((url) => url.pathname.startsWith('/api/'), async (route) => {
    const path = new URL(route.request().url()).pathname
    const method = route.request().method()
    const reply = (body: unknown, status = 200) => route.fulfill({ status, json: body, headers: { 'set-cookie': 'XSRF-TOKEN=test; Path=/; SameSite=Lax' } })
    if (path === '/api/auth/login') {
      state.account = 'second'
      state.expired = false
      return reply(SECOND)
    }
    if (path === '/api/me' && method === 'PATCH') {
      if (state.holdProfile) await profile.wait
      return reply({ ...FIRST, email: 'saved-first@example.test' })
    }
    if (['/api/me', '/api/favorites', '/api/reservations/me', '/api/reservations'].includes(path) && state.expired) {
      return reply({ status: 401, code: 'UNAUTHORIZED', detail: '로그인이 필요합니다.' }, 401)
    }
    if (path === '/api/me') return reply(state.account === 'first' ? { ...FIRST, role: admin ? 'ADMIN' : 'USER' } : SECOND)
    if (path === '/api/equipments') return reply([{ id: 9, assetNo: 'EQ-A', name: '테스트 카메라', category: '카메라', categoryId: 1, location: '방송실', locationId: 1, qty: 1, avail: 1, rented: 0, status: 'AVAILABLE' }])
    if (path === '/api/admin/reservations' || path === '/api/notices') return reply({ content: [], totalElements: 0 })
    if (path === '/api/admin/stats') return reply({ topEquipment: [], departments: [], monthCount: 0 })
    if (path === '/api/admin/stats/export') {
      await csv.wait
      return route.fulfill({ contentType: 'text/csv', body: 'private previous-user CSV', headers: { 'content-disposition': "attachment; filename*=UTF-8''report.csv" } })
    }
    if (path === '/api/reservations/me') {
      if (state.account === 'second') await rentals.wait
      return reply({ content: state.account === 'first' ? [PRIVATE_RENTAL] : [], totalElements: state.account === 'first' ? 1 : 0 })
    }
    return reply([])
  })
  return { state, rentals, profile, csv }
}

async function signInSecond(page: Page) {
  const login = page.getByRole('dialog', { name: '로그인' })
  await expect(login).toBeVisible()
  await login.getByLabel('아이디').fill(SECOND.loginId)
  await login.getByLabel('비밀번호', { exact: true }).fill('password123')
  await login.getByRole('button', { name: '로그인', exact: true }).click()
  await expect(login).toBeHidden()
}

async function expireAndSwitch(page: Page, state: { expired: boolean }) {
  state.expired = true
  await page.getByRole('tab', { name: '관심 장비', exact: true }).click()
  await signInSecond(page)
}

test('expired-session account switch never renders the previous rental cache', async ({ page }) => {
  const fixture = await portal(page)
  try {
    await page.goto('/my?tab=rent')
    await expect(page.getByText(/R-2610-SECRET/)).toBeVisible()
    await expireAndSwitch(page, fixture.state)
    await page.getByRole('tab', { name: '내 대여 내역', exact: true }).click()
    await expect(page.getByRole('tab', { name: '내 대여 내역', exact: true })).toHaveAttribute('aria-selected', 'true')
    await expect(page.getByText(/R-2610-SECRET/)).toHaveCount(0)
    fixture.rentals.release()
    await expect(page.getByText('해당 상태의 대여 내역이 없습니다.', { exact: true })).toBeVisible()
  } finally {
    fixture.rentals.release()
    fixture.profile.release()
  }
})

test('a delayed profile mutation cannot restore the previous login identity', async ({ page }) => {
  const fixture = await portal(page)
  try {
    await page.goto('/my?tab=info')
    await page.getByLabel('이메일 (알림 메일 받는 주소)').fill('saved-first@example.test')
    fixture.state.holdProfile = true
    const sent = page.waitForRequest((request) => request.method() === 'PATCH' && new URL(request.url()).pathname === '/api/me')
    await page.getByRole('button', { name: '저장', exact: true }).click()
    await sent
    await expireAndSwitch(page, fixture.state)
    await page.getByRole('tab', { name: '내 정보', exact: true }).click()
    await expect(page.locator('input[readonly]').filter({ visible: true }).nth(1)).toHaveValue(SECOND.loginId)
    const received = page.waitForResponse((response) => response.request().method() === 'PATCH' && new URL(response.url()).pathname === '/api/me')
    fixture.profile.release()
    await (await received).finished()
    await page.evaluate(() => new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))))
    await expect(page.locator('input[readonly]').filter({ visible: true }).nth(1)).toHaveValue(SECOND.loginId)
  } finally {
    fixture.rentals.release()
    fixture.profile.release()
  }
})

test('an expired rental submission cannot leave the previous draft for the next account', async ({ page }) => {
  const fixture = await portal(page)
  try {
    await page.goto('/rent')
    await page.getByRole('button', { name: '담기', exact: true }).click()
    await page.getByRole('button', { name: '신청서 작성', exact: true }).click()
    await page.getByPlaceholder('예: 10월 학교 홍보 영상 야외 촬영').fill('PRIVATE-FIRST-DRAFT')
    await page.getByRole('button', { name: '신청서 확인', exact: true }).click()
    fixture.state.expired = true
    await page.getByRole('button', { name: '대여 신청', exact: true }).click()
    await signInSecond(page)
    await expect(page.getByText('PRIVATE-FIRST-DRAFT', { exact: true })).toHaveCount(0)
    await expect(page.getByRole('button', { name: '신청서 작성', exact: true })).toBeDisabled()
  } finally {
    fixture.rentals.release()
    fixture.profile.release()
    fixture.csv.release()
  }
})

test('a delayed administrator CSV cannot download after an account switch', async ({ page }) => {
  const fixture = await portal(page, true)
  const downloads: string[] = []
  page.on('download', (download) => downloads.push(download.suggestedFilename()))
  try {
    await page.goto('/admin/stats')
    const sent = page.waitForRequest((request) => new URL(request.url()).pathname === '/api/admin/stats/export')
    await page.getByRole('button', { name: '엑셀 다운로드', exact: true }).click()
    await sent
    await page.getByRole('button', { name: '알림', exact: true }).click()
    await expect(page.getByText(/R-2610-SECRET/)).toBeVisible()
    await expireAndSwitch(page, fixture.state)
    const received = page.waitForResponse((response) => new URL(response.url()).pathname === '/api/admin/stats/export')
    fixture.csv.release()
    await (await received).finished()
    await page.evaluate(() => new Promise<void>((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve()))))
    expect(downloads).toEqual([])
  } finally {
    fixture.rentals.release()
    fixture.profile.release()
    fixture.csv.release()
  }
})

test('an administrator can still download CSV without an identity change', async ({ page }) => {
  const fixture = await portal(page, true)
  try {
    await page.goto('/admin/stats')
    fixture.csv.release()
    const downloaded = page.waitForEvent('download')
    await page.getByRole('button', { name: '엑셀 다운로드', exact: true }).click()
    expect((await downloaded).suggestedFilename()).toBe('report.csv')
  } finally {
    fixture.rentals.release()
    fixture.profile.release()
    fixture.csv.release()
  }
})
