import { defineConfig, devices } from '@playwright/test'

/**
 * 화면 흐름 E2E. 백엔드(local 프로필, 데모 데이터)와 DB가 떠 있어야 한다:
 *   docker compose up -d db && (cd ../Backend && ./gradlew bootRun)
 * 프론트 개발 서버는 없으면 띄우고, 이미 떠 있으면 그대로 쓴다.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 60_000,
  use: {
    baseURL: 'http://localhost:5173',
    locale: 'ko-KR',
    timezoneId: 'Asia/Seoul',
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: 'npm run dev',
    url: 'http://localhost:5173',
    reuseExistingServer: true,
  },
})
