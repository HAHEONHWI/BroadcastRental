import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    // 백엔드(Spring Boot)가 뜨면 /api 요청을 그대로 넘긴다
    proxy: { '/api': 'http://localhost:8080' },
  },
})
