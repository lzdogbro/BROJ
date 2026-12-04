<template>
  <div class="slide-verify" :style="{ width: w + 'px' }">
    <div
      class="sv-canvas-wrap"
      :style="{ width: w + 'px', height: h + 'px' }"
    >
      <canvas ref="canvas" :width="w" :height="h"></canvas>
      <div
        v-if="imgLoaded && !success"
        class="sv-block"
        :style="blockStyle"
      ></div>
      <div
        v-if="success"
        class="sv-success"
      ></div>
    </div>
    <div
      class="sv-slider"
      :style="{ width: w + 'px', height: sliderH + 'px' }"
      @mousedown.prevent="onDown"
      @touchstart.prevent="onDown"
    >
      <div class="sv-slider-bg">{{ success ? successText : sliderText }}</div>
      <div
        class="sv-slider-mask"
        :style="{ width: success ? w + 'px' : offsetX + l / 2 + 'px' }"
      ></div>
      <div
        class="sv-slider-btn"
        :style="{ left: success ? w - sliderH + 'px' : offsetX + 'px' }"
      >
        <i class="sv-slider-btn-icon">{{ success ? '✓' : '→' }}</i>
      </div>
    </div>
  </div>
</template>

<script>
export default {
  name: 'SlideVerify',
  props: {
    l: { type: Number, default: 42 },
    r: { type: Number, default: 10 },
    w: { type: Number, default: 325 },
    h: { type: Number, default: 100 },
    accuracy: { type: Number, default: 3 },
    imgs: { type: Array, default: () => [] },
    sliderText: { type: String, default: '向右滑动完成验证' },
  },
  data() {
    return {
      sliderH: 34,
      offsetX: 0,
      holeX: 0,
      holeY: 0,
      success: false,
      dragging: false,
      startDragX: 0,
      startOffsetX: 0,
      img: null,
      imgLoaded: false,
    }
  },
  computed: {
    blockStyle() {
      return {
        width: this.l + 'px',
        height: this.l + 'px',
        left: this.offsetX + 'px',
        top: this.holeY + 'px',
        backgroundImage: this.img ? `url(${this.img.src})` : 'none',
        backgroundPosition: `-${this.holeX}px -${this.holeY}px`,
        backgroundSize: `${this.w}px ${this.h}px`,
        borderRadius: this.r + 'px',
      }
    },
    successText() {
      return '验证通过'
    },
  },
  mounted() {
    this.refresh()
  },
  beforeUnmount() {
    document.removeEventListener('mousemove', this.onMove)
    document.removeEventListener('mouseup', this.onUp)
    document.removeEventListener('touchmove', this.onMove)
    document.removeEventListener('touchend', this.onUp)
  },
  methods: {
    refresh() {
      this.success = false
      this.offsetX = 0
      this.resetHole()
      this.pickImage()
    },
    resetHole() {
      // 洞位置：横向留出 l 的边距，纵向随机
      this.holeX = Math.floor(Math.random() * (this.w - this.l * 2)) + this.l
      this.holeY = Math.floor(Math.random() * (this.h - this.l))
    },
    pickImage() {
      this.imgLoaded = false
      const list = this.imgs || []
      if (list.length === 0) {
        this.drawPlaceholder()
        return
      }
      const src = list[Math.floor(Math.random() * list.length)]
      const img = new Image()
      img.crossOrigin = 'anonymous'
      img.onload = () => {
        this.img = img
        this.imgLoaded = true
        this.$nextTick(() => this.draw())
      }
      img.onerror = () => {
        this.drawPlaceholder()
      }
      img.src = src
    },
    drawPlaceholder() {
      const canvas = this.$refs.canvas
      if (!canvas) return
      const ctx = canvas.getContext('2d')
      ctx.fillStyle = '#eef1f6'
      ctx.fillRect(0, 0, this.w, this.h)
      this.drawHole(ctx)
      this.img = null
      this.imgLoaded = false
    },
    draw() {
      const canvas = this.$refs.canvas
      if (!canvas) return
      const ctx = canvas.getContext('2d')
      ctx.clearRect(0, 0, this.w, this.h)
      if (this.img) {
        ctx.drawImage(this.img, 0, 0, this.w, this.h)
      } else {
        ctx.fillStyle = '#eef1f6'
        ctx.fillRect(0, 0, this.w, this.h)
      }
      this.drawHole(ctx)
    },
    drawHole(ctx) {
      ctx.save()
      ctx.fillStyle = 'rgba(0,0,0,0.35)'
      this.roundRect(ctx, this.holeX, this.holeY, this.l, this.l, this.r)
      ctx.fill()
      ctx.restore()
    },
    roundRect(ctx, x, y, w, h, r) {
      r = Math.min(r, w / 2, h / 2)
      ctx.beginPath()
      ctx.moveTo(x + r, y)
      ctx.lineTo(x + w - r, y)
      ctx.arcTo(x + w, y, x + w, y + r, r)
      ctx.lineTo(x + w, y + h - r)
      ctx.arcTo(x + w, y + h, x + w - r, y + h, r)
      ctx.lineTo(x + r, y + h)
      ctx.arcTo(x, y + h, x, y + h - r, r)
      ctx.lineTo(x, y + r)
      ctx.arcTo(x, y, x + r, y, r)
      ctx.closePath()
    },
    onDown(e) {
      if (this.success) return
      this.dragging = true
      const clientX = e.touches ? e.touches[0].clientX : e.clientX
      this.startDragX = clientX
      this.startOffsetX = this.offsetX
      document.addEventListener('mousemove', this.onMove)
      document.addEventListener('mouseup', this.onUp)
      document.addEventListener('touchmove', this.onMove, { passive: false })
      document.addEventListener('touchend', this.onUp)
    },
    onMove(e) {
      if (!this.dragging) return
      const clientX = e.touches ? e.touches[0].clientX : e.clientX
      const delta = clientX - this.startDragX
      let x = this.startOffsetX + delta
      if (x < 0) x = 0
      if (x > this.w - this.l) x = this.w - this.l
      this.offsetX = x
    },
    onUp() {
      if (!this.dragging) return
      this.dragging = false
      document.removeEventListener('mousemove', this.onMove)
      document.removeEventListener('mouseup', this.onUp)
      document.removeEventListener('touchmove', this.onMove)
      document.removeEventListener('touchend', this.onUp)
      if (Math.abs(this.offsetX - this.holeX) <= this.accuracy) {
        this.success = true
        this.$emit('success', { x: this.offsetX, y: this.holeY })
      } else {
        this.$emit('fail')
        this.$emit('again')
        this.$emit('refresh')
        this.offsetX = 0
      }
    },
  },
}
</script>

<style scoped>
.slide-verify {
  user-select: none;
}
.sv-canvas-wrap {
  position: relative;
  overflow: hidden;
}
.sv-canvas-wrap canvas {
  display: block;
}
.sv-block {
  position: absolute;
  cursor: grab;
  box-shadow: 0 0 6px rgba(0, 0, 0, 0.4);
}
.sv-success {
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(64, 158, 255, 0.25);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
}
.sv-slider {
  position: relative;
  margin-top: 4px;
  background: #e8e8e8;
  border-radius: 3px;
  text-align: center;
  cursor: pointer;
}
.sv-slider-bg {
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  line-height: 34px;
  font-size: 13px;
  color: #999;
}
.sv-slider-mask {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  background: #d1e9ff;
  border-radius: 3px;
}
.sv-slider-btn {
  position: absolute;
  top: 0;
  width: 34px;
  height: 34px;
  background: #fff;
  border: 1px solid #ccc;
  border-radius: 3px;
  cursor: pointer;
  box-sizing: border-box;
}
.sv-slider-btn-icon {
  font-style: normal;
  line-height: 32px;
  color: #409eff;
}
</style>
