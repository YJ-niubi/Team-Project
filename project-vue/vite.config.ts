import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// @ 指向 src，代码里用 '@/api/user' 这种写法
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) }
  },
  server: {
    // 开发时把 /api 请求转发到后端 8080，避免跨域
    proxy: {
      '/api': 'http://localhost:8080'
    }
  }
})
