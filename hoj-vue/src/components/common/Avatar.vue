<template>
  <div
    class="vue-avatar--wrapper"
    :style="wrapperStyle"
    :aria-label="username || initials || alt"
    :title="title"
  >
    <img
      v-if="!loadFailed"
      :src="avatarSrc"
      :style="imgStyle"
      :alt="alt"
      @error="loadFailed = true"
    />
    <div v-else :style="[imgStyle, initialsStyle]">
      <span :style="initialsTextStyle">{{ initialsText }}</span>
    </div>
  </div>
</template>

<script>
import defaultBoy from '@/assets/default-boy.png'
import defaultGirl from '@/assets/default-girl.png'

const COLORS = [
  '#1abc9c', '#2ecc71', '#3498db', '#9b59b6', '#34495e',
  '#16a085', '#27ae60', '#2980b9', '#8e44ad', '#2c3e50',
  '#f1c40f', '#e67e22', '#e74c3c', '#95a5a6', '#f39c12',
  '#d35400', '#c0392b', '#bdc3c7', '#7f8c8d',
]

function hashCode(str) {
  let hash = 0
  for (let i = 0; i < str.length; i++) {
    hash = str.charCodeAt(i) + ((hash << 5) - hash)
  }
  return hash
}

export default {
  name: 'Avatar',
  props: {
    username: { type: String, default: '' },
    initials: { type: String, default: '' },
    inline: { type: Boolean, default: false },
    size: { type: Number, default: 50 },
    src: { type: String, default: '' },
    gender: { type: String, default: '' },
    color: { type: String, default: '' },
    backgroundColor: { type: String, default: '' },
    borderRadius: { type: String, default: '50%' },
    alt: { type: String, default: 'avatar' },
    title: { type: String, default: '' },
    customStyle: { type: Object, default: () => ({}) },
  },
  data() {
    return { loadFailed: false }
  },
  watch: {
    src() {
      this.loadFailed = false
    },
  },
  computed: {
    avatarSrc() {
      if (this.src?.trim()) return this.src.trim()
      return this.gender === 'female' ? defaultGirl : defaultBoy
    },
    initialsText() {
      let name = this.initials
      if (!name) name = this.username || ''
      const parts = name.trim().split(/\s+/)
      if (parts.length >= 2 && parts[0] && parts[parts.length - 1]) {
        return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
      }
      return (name.charAt(0) || '').toUpperCase()
    },
    bgColor() {
      if (this.color) return this.color
      if (this.backgroundColor) return this.backgroundColor
      const hash = hashCode(this.username || this.initials || 'avatar')
      return COLORS[Math.abs(hash) % COLORS.length]
    },
    wrapperStyle() {
      return {
        display: this.inline ? 'inline-block' : 'block',
        width: this.size + 'px',
        height: this.size + 'px',
        ...this.customStyle,
      }
    },
    imgStyle() {
      return {
        width: '100%',
        height: '100%',
        borderRadius: this.borderRadius,
        objectFit: 'cover',
        verticalAlign: 'middle',
        userSelect: 'none',
      }
    },
    initialsStyle() {
      return {
        background: this.bgColor,
        color: '#fff',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
      }
    },
    initialsTextStyle() {
      return {
        fontSize: Math.max(10, Math.floor(this.size / 2)) + 'px',
        lineHeight: '1',
        fontWeight: 500,
        whiteSpace: 'nowrap',
      }
    },
  },
}
</script>
