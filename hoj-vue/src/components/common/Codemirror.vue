<template>
  <div class="cm-wrapper"></div>
</template>

<script>
import CodeMirror from 'codemirror'
import 'codemirror/lib/codemirror.css'
import { markRaw } from 'vue'

export default {
  name: 'Codemirror',
  props: {
    value: { type: String, default: '' },
    modelValue: { type: String, default: '' },
    options: { type: Object, default: () => ({}) },
  },
  data() {
    return { editor: null }
  },
  computed: {
    initialValue() {
      // oj 端用 :value，admin 端用 v-model（modelValue）
      return this.modelValue !== '' ? this.modelValue : this.value
    },
  },
  watch: {
    value(nv) {
      if (this.editor && nv !== this.editor.getValue()) {
        this.editor.setValue(nv)
      }
    },
    modelValue(nv) {
      if (this.editor && nv !== this.editor.getValue()) {
        this.editor.setValue(nv)
      }
    },
    options: {
      deep: true,
      handler(nv) {
        if (this.editor && nv) {
          for (const k in nv) {
            this.editor.setOption(k, nv[k])
          }
        }
      },
    },
  },
  mounted() {
    // CodeMirror keeps identity-sensitive internal state; Vue proxies break its selections.
    this.editor = markRaw(CodeMirror(this.$el, { ...this.options, value: this.initialValue }))
    this.editor.on('change', (cm) => {
      const v = cm.getValue()
      this.$emit('change', v)
      this.$emit('input', v)
      this.$emit('update:modelValue', v)
      this.$emit('update:value', v)
    })
    // 首次挂载时把编辑器真实内容回写给父组件，避免 code 一直为空、
    // 只有用户输入触发 change 后才同步。
    this.$nextTick(() => {
      const v = this.editor.getValue()
      if (v !== this.value && v !== this.modelValue) {
        this.$emit('change', v)
        this.$emit('input', v)
        this.$emit('update:modelValue', v)
        this.$emit('update:value', v)
      }
    })
    // Refresh measurements when a split pane or a previously hidden editor changes size.
    this.resizeObserver = new ResizeObserver(() => this.editor?.refresh())
    this.resizeObserver.observe(this.$el)
  },
  beforeUnmount() {
    this.resizeObserver?.disconnect()
    if (this.editor) {
      this.editor = null
    }
  },
}
</script>
