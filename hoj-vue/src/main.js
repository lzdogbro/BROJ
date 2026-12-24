import { createApp } from 'vue'
import App from './App.vue'
import store from './store'
import router from './router'
import i18n from '@/i18n'
import { injectRouterStore } from '@/common/api'

// 注入 router/store 到 api(api.js 不静态 import 二者,避免循环依赖)
injectRouterStore(router, store)

import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'

import 'font-awesome/css/font-awesome.min.css'
import '@/assets/display.css'
import axios from 'axios'
import { copyText } from '@/common/clipboard'

import Md_Katex from '@iktakahiro/markdown-it-katex'
import MarkdownIt from 'markdown-it'

// Markdown 编辑器（原 mavon-editor → v-md-editor，全局注册 <v-md-editor>）
import VueMarkdownEditor from '@kangc/v-md-editor'
import vmGithubTheme from '@kangc/v-md-editor/lib/theme/github.js'
import hljs from 'highlight.js'
import createLineNumberPlugin from '@kangc/v-md-editor/lib/plugins/line-number/index.js'
import createCopyCodePlugin from '@kangc/v-md-editor/lib/plugins/copy-code/index.js'
import createKatexPlugin from '@kangc/v-md-editor/lib/plugins/katex/npm'
import '@kangc/v-md-editor/lib/style/base-editor.css'
import '@kangc/v-md-editor/lib/theme/style/github.css'
import '@kangc/v-md-editor/lib/plugins/copy-code/copy-code.css'

import 'xe-utils'
import VXETable, { VxeUI } from 'vxe-table'
import VxeUIAll from 'vxe-pc-ui'
import 'vxe-pc-ui/lib/style.css'
import 'vxe-table/lib/style.css'

import Katex from '@/common/katex'
import highlight from '@/common/highlight'
import filters from '@/common/filters'

import VueCropper from 'vue-cropper'

import * as echarts from 'echarts'
import ECharts from 'vue-echarts'

import VueDOMPurifyHTML from 'vue-dompurify-html'
import Particles from '@/components/common/Particles.vue'

const app = createApp(App)

// 粒子背景（原 vue-particles，admin 登录页使用）
app.component('vue-particles', Particles)

// 注册 element-plus 全部图标组件（供 <el-icon><Xxx /></el-icon> 使用）
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}
// 全局暴露图标映射，供 :icon="$icons.Xxx" / :prefix-icon="$icons.Xxx" 使用
app.config.globalProperties.$icons = ElementPlusIconsVue

app.use(store)
app.use(router)
app.use(i18n)
app.use(ElementPlus)
app.use(VueDOMPurifyHTML)

// 编辑器自行渲染高亮、行号和复制按钮，避免旧的 DOM 装饰脚本干扰实时预览。
VueMarkdownEditor.use(vmGithubTheme, { Hljs: hljs })
VueMarkdownEditor.use(createLineNumberPlugin())
VueMarkdownEditor.use(createCopyCodePlugin())
// 编辑器预览支持数学公式（KaTeX，用本地 npm 依赖，不走 CDN）
VueMarkdownEditor.use(createKatexPlugin())
app.use(VueMarkdownEditor)

// 图表：vue-echarts v6 + echarts 全量注册
app.component('ECharts', ECharts)
app.component('VChart', ECharts)
window.echarts = echarts

// 表格组件（vxe-table 4.x：i18n 通过 VxeUI.setConfig 路由到 vue-i18n）
VxeUI.setConfig({
  i18n: (key, value) => i18n.global.t(key, value),
})
app.use(VXETable)
app.use(VxeUIAll)

// 自定义指令：数学公式渲染 / 代码高亮
app.use(Katex)
app.use(highlight)

// 图像裁剪
app.use(VueCropper)

// 全局属性（Vue.prototype.* 迁移到 app.config.globalProperties）
app.config.globalProperties.$axios = axios
app.config.globalProperties.$http = axios
app.config.globalProperties.$notify = ElNotification
app.config.globalProperties.$msgbox = ElMessageBox
app.config.globalProperties.$msg = ElMessage
app.config.globalProperties.$copyText = copyText

// markdown-it 实例（带 katex 插件），供 this.$markDown.render() 使用
const markdownIt = new MarkdownIt().use(Md_Katex)
app.config.globalProperties.$markDown = markdownIt

// Vue2 全局过滤器 → Vue3 全局属性（模板中 `x | localtime` 改为 `$localtime(x)`）
for (const key in filters) {
  app.config.globalProperties['$' + key] = filters[key]
}

app.mount('#app')
