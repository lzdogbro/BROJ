import { createI18n } from 'vue-i18n'
import storage from '@/common/storage'

// element-plus 语言包（单独传给 ElementPlus 的 locale，不并入 messages）
import elenUS from 'element-plus/es/locale/lang/en'
import elzhCN from 'element-plus/es/locale/lang/zh-cn'
import elzhTW from 'element-plus/es/locale/lang/zh-tw'
import eljaJP from 'element-plus/es/locale/lang/ja'
import elkoKR from 'element-plus/es/locale/lang/ko'

// vxe-table 语言包
import vxeEnUS from 'vxe-table/lib/locale/lang/en-US'
import vxeZhCN from 'vxe-table/lib/locale/lang/zh-CN'
import vxeZhTW from 'vxe-table/lib/locale/lang/zh-TW'
import vxeJaJP from 'vxe-table/lib/locale/lang/ja-JP'
import vxeKoKR from 'vxe-table/lib/locale/lang/ko-KR'

// oj + admin 业务语言包
import { m as ojEnUS } from './oj/en-US'
import { m as ojZhCN } from './oj/zh-CN'
import { m as ojZhTW } from './oj/zh-TW'
import { m as ojJaJP } from './oj/ja-JP'
import { m as ojKoKR } from './oj/ko-KR'
import { m as adminEnUS } from './admin/en-US'
import { m as adminZhCN } from './admin/zh-CN'
import { m as adminZhTW } from './admin/zh-TW'
import { m as adminJaJP } from './admin/ja-JP'
import { m as adminKoKR } from './admin/ko-KR'

const languages = [
  { value: 'en-US', label: 'English', el: elenUS, vxe: vxeEnUS, oj: ojEnUS, admin: adminEnUS },
  { value: 'zh-CN', label: '简体中文', el: elzhCN, vxe: vxeZhCN, oj: ojZhCN, admin: adminZhCN },
  { value: 'zh-TW', label: '正體中文', el: elzhTW, vxe: vxeZhTW, oj: ojZhTW, admin: adminZhTW },
  { value: 'ja-JP', label: '日本語', el: eljaJP, vxe: vxeJaJP, oj: ojJaJP, admin: adminJaJP },
  { value: 'ko-KR', label: '한국어', el: elkoKR, vxe: vxeKoKR, oj: ojKoKR, admin: adminKoKR },
]

const messages = {}
// element-plus 各语言的 locale 映射，供全局切换语言时使用
const elementPlusLocales = {}

for (let lang of languages) {
  let m = Object.assign({}, lang.oj, lang.admin)
  messages[lang.value] = Object.assign({ m: m }, lang.vxe)
  elementPlusLocales[lang.value] = lang.el
}

const i18n = createI18n({
  legacy: true,
  locale: storage.get('Web_Language') || 'zh-CN',
  fallbackLocale: 'en-US',
  messages: messages,
})

function getLangLabelByValue(value) {
  for (let lang of languages) {
    if (lang.value == value) {
      return lang.label
    }
  }
  return 'unknown'
}

export { languages, getLangLabelByValue, elementPlusLocales }
export default i18n
