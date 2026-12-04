import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
      // markdown-it 依赖 Node 内置 punycode（浏览器无），映射到 polyfill 包，避免被 externalize 成空壳
      punycode: 'punycode/',
    },
    // Vue CLI 允许省略 .vue 扩展名，Vite 默认不解析，这里补齐
    extensions: ['.mjs', '.js', '.mts', '.ts', '.jsx', '.tsx', '.json', '.vue'],
  },
  base: '/',
  server: {
    host: '0.0.0.0',
    port: 8066,
    proxy: {
      // 以 '/api' 开头的请求代理转发到后端服务器
      '/api': {
        target: 'http://localhost:6688',
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    assetsDir: 'assets',
    sourcemap: false,
    // 入口曾被打成 6.9MB 单包（element-plus/vxe/echarts/编辑器全量静态 import 所致）。
    // 按库拆 vendor chunk：首屏并行加载 + 稳定库可长缓存；单个大库（如 echarts）仍会超 500k，属正常，阈值相应上修。
    chunkSizeWarningLimit: 1500,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return
          if (id.includes('element-plus') || id.includes('@element-plus')) return 'vendor-element-plus'
          if (id.includes('echarts') || id.includes('zrender') || id.includes('vue-echarts')) return 'vendor-echarts'
          if (id.includes('vxe-table') || id.includes('vxe-pc-ui') || id.includes('@vxe-ui') || id.includes('xe-utils')) return 'vendor-vxe'
          if (id.includes('highlight.js')) return 'vendor-highlight'
          if (id.includes('katex')) return 'vendor-katex'
          if (id.includes('v-md-editor') || id.includes('markdown-it') || id.includes('punycode')) return 'vendor-editor'
          if (id.includes('vue-router') || id.includes('vuex') || id.includes('vue-i18n') || id.includes('axios')) return 'vendor-vue'
          return 'vendor'
        },
      },
    },
  },
})
