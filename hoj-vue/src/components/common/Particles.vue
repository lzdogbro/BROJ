<template>
  <div class="particles-container">
    <canvas ref="canvas"></canvas>
  </div>
</template>

<script>
export default {
  name: 'VueParticles',
  props: {
    color: { type: String, default: '#dedede' },
    particleOpacity: { type: Number, default: 0.7 },
    particlesNumber: { type: Number, default: 80 },
    shapeType: { type: String, default: 'circle' },
    particleSize: { type: Number, default: 4 },
    linesColor: { type: String, default: '#dedede' },
    linesWidth: { type: Number, default: 1 },
    lineLinked: { type: Boolean, default: true },
    lineOpacity: { type: Number, default: 0.4 },
    linesDistance: { type: Number, default: 150 },
    moveSpeed: { type: Number, default: 3 },
    hoverEffect: { type: Boolean, default: true },
    hoverMode: { type: String, default: 'grab' },
    clickEffect: { type: Boolean, default: true },
    clickMode: { type: String, default: 'push' },
  },
  data() {
    return { particles: [], raf: null, w: 0, h: 0, ctx: null }
  },
  mounted() {
    this.init()
    window.addEventListener('resize', this.onResize)
  },
  beforeUnmount() {
    cancelAnimationFrame(this.raf)
    window.removeEventListener('resize', this.onResize)
  },
  methods: {
    onResize() {
      this.init()
    },
    init() {
      const canvas = this.$refs.canvas
      if (!canvas) return
      this.w = window.innerWidth
      this.h = window.innerHeight
      canvas.width = this.w
      canvas.height = this.h
      this.ctx = canvas.getContext('2d')
      this.particles = []
      const n = this.particlesNumber
      for (let i = 0; i < n; i++) {
        this.particles.push({
          x: Math.random() * this.w,
          y: Math.random() * this.h,
          vx: (Math.random() - 0.5) * this.moveSpeed,
          vy: (Math.random() - 0.5) * this.moveSpeed,
          r: this.particleSize * (0.5 + Math.random()),
        })
      }
      cancelAnimationFrame(this.raf)
      this.tick()
    },
    tick() {
      const ctx = this.ctx
      if (!ctx) return
      ctx.clearRect(0, 0, this.w, this.h)
      const ps = this.particles
      if (this.lineLinked) {
        for (let i = 0; i < ps.length; i++) {
          for (let j = i + 1; j < ps.length; j++) {
            const dx = ps[i].x - ps[j].x
            const dy = ps[i].y - ps[j].y
            const d = Math.sqrt(dx * dx + dy * dy)
            if (d < this.linesDistance) {
              ctx.strokeStyle = this.linesColor
              ctx.globalAlpha = this.lineOpacity * (1 - d / this.linesDistance)
              ctx.lineWidth = this.linesWidth
              ctx.beginPath()
              ctx.moveTo(ps[i].x, ps[i].y)
              ctx.lineTo(ps[j].x, ps[j].y)
              ctx.stroke()
              ctx.globalAlpha = 1
            }
          }
        }
      }
      for (const p of ps) {
        p.x += p.vx
        p.y += p.vy
        if (p.x < 0 || p.x > this.w) p.vx *= -1
        if (p.y < 0 || p.y > this.h) p.vy *= -1
        ctx.fillStyle = this.color
        ctx.globalAlpha = this.particleOpacity
        ctx.beginPath()
        ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2)
        ctx.fill()
        ctx.globalAlpha = 1
      }
      this.raf = requestAnimationFrame(this.tick)
    },
  },
}
</script>

<style scoped>
.particles-container {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 0;
  pointer-events: none;
}
canvas {
  width: 100%;
  height: 100%;
}
</style>
