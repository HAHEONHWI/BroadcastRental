import { expect, test, type Browser, type Page } from '@playwright/test'

/** 가입 → 관리자 승인 → 대여 신청 → 승인 → 출고 → 반납까지 두 사람(유저, 관리자)이 화면으로 진행한다 */

const ADMIN = { id: 'admin', pw: 'admin1234' }

async function login(browser: Browser, id: string, pw: string): Promise<Page> {
  const page = await (await browser.newContext()).newPage()
  await page.goto('/')
  await page.getByRole('button', { name: '로그인', exact: true }).first().click()
  const dialog = page.getByRole('dialog', { name: '로그인' })
  await dialog.getByLabel('아이디').fill(id)
  await dialog.getByLabel('비밀번호', { exact: true }).fill(pw)
  await dialog.getByRole('button', { name: '로그인', exact: true }).click()
  await expect(dialog).toBeHidden()
  return page
}

test('가입부터 반납까지', async ({ browser, isMobile }, testInfo) => {
  const loginId = `e2e${Date.now()}-${testInfo.workerIndex}`
  const password = 'password123'

  // 1. 회원가입 (교사 부서)
  const guest = await (await browser.newContext()).newPage()
  await guest.goto('/')
  await expect(guest.getByRole('heading', { name: '공지사항' })).toBeVisible()
  await guest.screenshot({ path: testInfo.outputPath('home.png'), fullPage: true })
  if (isMobile) await guest.getByRole('button', { name: '전체', exact: true }).click()
  await guest.getByRole('button', { name: '회원가입' }).first().click()
  const signup = guest.getByRole('dialog', { name: '회원가입' })
  await signup.getByLabel('이름 *').fill('이투이')
  await signup.getByLabel('아이디 (학번 · 교직원 번호) *').fill(loginId)
  await signup.getByLabel('비밀번호 *').fill(password)
  await signup.getByLabel(/부서 \*/).selectOption({ label: '교사' })
  await signup.getByRole('button', { name: '가입하기' }).click()
  await expect(guest.getByText('가입 신청이 완료되었습니다')).toBeVisible()

  // 2. 승인 전에는 로그인할 수 없다
  const loginDialog = guest.getByRole('dialog', { name: '로그인' })
  await loginDialog.getByLabel('아이디').fill(loginId)
  await loginDialog.getByLabel('비밀번호', { exact: true }).fill(password)
  await loginDialog.getByRole('button', { name: '로그인', exact: true }).click()
  await expect(loginDialog.getByText('관리자 승인 대기 중인 계정입니다.')).toBeVisible()

  // 3. 관리자가 가입 승인
  const admin = await login(browser, ADMIN.id, ADMIN.pw)
  await admin.goto('/admin/system?tab=signup')
  const signupRow = admin.getByRole('row').filter({ hasText: loginId })
  await signupRow.getByRole('button', { name: '승인' }).click()
  await expect(admin.getByText('가입을 승인했습니다')).toBeVisible()
  await expect(signupRow).toBeHidden()

  // 4. 유저가 로그인해서 렌즈 1대를 신청
  const user = await login(browser, loginId, password)
  await user.goto('/rent')
  await user.getByLabel('대여 가능한 장비 검색').fill('24-70')
  await user.getByRole('button', { name: '담기' }).click()
  await user.getByRole('button', { name: '신청서 작성' }).click()
  await user.getByPlaceholder('예: 10월 학교 홍보 영상 야외 촬영').fill('E2E 테스트 촬영')
  await user.getByRole('button', { name: '신청서 확인' }).click()
  await user.getByRole('button', { name: '대여 신청', exact: true }).click()
  await expect(user.getByText('대여신청이 접수되었습니다')).toBeVisible()
  const rentalNo = (await user.getByText(/^R-\d{4}-\d{3,}$/).innerText()).trim()
  await user.screenshot({ path: testInfo.outputPath('rental-complete.png'), fullPage: true })

  // 5. 관리자: 승인 → 출고 → 반납
  const rentalRow = () => admin.getByRole('row').filter({ hasText: rentalNo })
  await admin.goto('/admin/rentals?tab=approve')
  await rentalRow().getByRole('button', { name: '승인', exact: true }).click()
  await expect(admin.getByText(`${rentalNo} 승인 완료`)).toBeVisible()
  await admin.goto('/admin/rentals?tab=checkout')
  await rentalRow().getByRole('button', { name: '출고 처리' }).click()
  await expect(admin.getByText(`${rentalNo} 출고 처리 완료`)).toBeVisible()
  await admin.goto('/admin/rentals?tab=return')
  await rentalRow().getByRole('button', { name: '반납 처리' }).click()
  await expect(admin.getByText(`${rentalNo} 반납 처리 완료`)).toBeVisible()

  // 6. 유저의 내 대여 내역에 반납 완료로 보인다
  await user.goto('/my?tab=rent')
  // 대여 번호와 상태를 함께 가진 가장 안쪽 줄
  await expect(user.locator('div').filter({ hasText: rentalNo }).filter({ hasText: '반납완료' }).last()).toBeVisible()

  // 7. 비밀번호를 잊은 유저: 관리자가 임시 비밀번호를 만들어 주고, 유저는 로그인해서 새 비밀번호로 바꾼다
  await admin.goto('/admin/system?tab=users')
  await admin.getByRole('row').filter({ hasText: loginId }).getByRole('button', { name: /비밀번호 초기화/ }).click()
  await admin.getByRole('alertdialog').getByRole('button', { name: '확인' }).click()
  const issued = admin.getByRole('dialog', { name: '임시 비밀번호' })
  const temp = (await issued.locator('code').innerText()).trim()
  await issued.getByRole('button', { name: '확인' }).click()

  const again = await login(browser, loginId, temp)
  await again.getByRole('link', { name: /임시 비밀번호로 로그인했습니다/ }).click()
  await again.getByLabel('임시 비밀번호').fill(temp)
  await again.getByLabel('새 비밀번호 (8자 이상)').fill('changed1234')
  await again.getByLabel('새 비밀번호 확인').fill('changed1234')
  await again.getByRole('button', { name: '비밀번호 바꾸기' }).click()
  await expect(again.getByText('비밀번호를 바꿨습니다')).toBeVisible()
  await expect(again.getByRole('link', { name: /임시 비밀번호로 로그인했습니다/ })).toBeHidden()
})
