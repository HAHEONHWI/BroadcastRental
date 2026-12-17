import { defineConfig, devices } from '@playwright/test'

/**
 * 화면 흐름 E2E. 백엔드(local 프로필, 데모 데이터)와 DB가 떠 있어야 한다:
 *   docker compose up -d db && (cd ../Backend && ./gradlew bootRun)
 * 프론트 개발 서버는 없으면 띄우고, 이미 떠 있으면 그대로 쓴다.
 * 5173 을 다른 프로젝트가 쓰고 있으면 E2E_PORT=5174 npm run test:e2e 처럼 포트를 바꾼다.
 */
const PORT = process.env.E2E_PORT ?? '5173'

export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  // 두 화면 테스트가 같은 DB의 재고와 승인 상태를 바꾸므로 순차 실행한다.
  workers: 1,
  use: {
    baseURL: `http://localhost:${PORT}`,
    locale: 'ko-KR',
    timezoneId: 'Asia/Seoul',
    trace: 'retain-on-failure',
  },
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] } },
    { name: 'mobile-chromium', use: { ...devices['Pixel 7'] } },
  ],
  webServer: {
    command: `npm run dev -- --port ${PORT} --strictPort`,
    url: `http://localhost:${PORT}`,
    reuseExistingServer: true,
  },
})
