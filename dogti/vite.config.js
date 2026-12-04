import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
export default defineConfig({
  plugins: [vue()],
  server: { port: 8070, strictPort: true, proxy: { '/api': 'http://localhost:6688' } },
  build: { rollupOptions: { output: { manualChunks: { ui: ['element-plus'], vue: ['vue', 'vue-router'] } } } },
})
