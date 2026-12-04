<template>
  <div class="calendar-heatmap">
    <div class="ch-body">
      <div class="ch-days">
        <span v-for="(d, i) in dayLabels" :key="'d' + i" class="ch-day">{{ d }}</span>
      </div>
      <div class="ch-main">
        <div class="ch-months">
          <span
            v-for="(m, i) in monthLabels"
            :key="'m' + i"
            class="ch-month"
            :style="{ left: m.left + 'px' }"
          >{{ m.label }}</span>
        </div>
        <div class="ch-grid">
          <div v-for="(week, wi) in weeks" :key="'w' + wi" class="ch-week">
            <div
              v-for="(day, di) in week"
              :key="wi + '-' + di"
              class="ch-cell"
              :style="{ background: day.color }"
              :title="day.title"
            ></div>
          </div>
        </div>
      </div>
    </div>
    <div class="ch-legend">
      <span class="ch-legend-text">{{ locale.less || 'Less' }}</span>
      <span
        v-for="(c, i) in rangeColor"
        :key="'l' + i"
        class="ch-legend-cell"
        :style="{ background: c }"
      ></span>
      <span class="ch-legend-text">{{ locale.more || 'More' }}</span>
    </div>
  </div>
</template>

<script>
function fmt(d) {
  const y = d.getFullYear()
  const m = ('0' + (d.getMonth() + 1)).slice(-2)
  const day = ('0' + d.getDate()).slice(-2)
  return `${y}-${m}-${day}`
}

export default {
  name: 'CalendarHeatmap',
  props: {
    values: { type: Array, default: () => [] },
    endDate: { type: String, default: '' },
    tooltipUnit: { type: String, default: '' },
    locale: { type: Object, default: () => ({}) },
    rangeColor: {
      type: Array,
      default: () => ['#ebedf0', '#9be9a8', '#40c463', '#30a14e', '#216e39'],
    },
  },
  data() {
    return { weeks: [], monthLabels: [], dayLabels: [] }
  },
  mounted() {
    this.build()
  },
  watch: {
    values: 'build',
    endDate: 'build',
  },
  methods: {
    colorFor(count) {
      const range = this.rangeColor || []
      if (!count || count <= 0) return range[0] || '#ebedf0'
      if (count < 3) return range[1] || range[0]
      if (count < 6) return range[2] || range[1]
      if (count < 10) return range[3] || range[2]
      return range[4] || range[3]
    },
    build() {
      const counts = {}
      ;(this.values || []).forEach((v) => {
        const d = (v.date || '').slice(0, 10)
        if (d) counts[d] = (counts[d] || 0) + (v.count || 1)
      })

      let end = this.endDate ? new Date(this.endDate) : new Date()
      if (isNaN(end.getTime())) end = new Date()

      // 网格固定 53 周 × 7 天，以周日为起点、周六为终点
      const gridEnd = new Date(end)
      gridEnd.setDate(gridEnd.getDate() + (6 - gridEnd.getDay()))
      const gridStart = new Date(gridEnd)
      gridStart.setDate(gridStart.getDate() - (52 * 7 + 6))

      const months = this.locale.months || []
      const dayNames = (this.locale.days || []).map((x) => String(x).slice(0, 2))

      const weeks = []
      const monthMap = {}
      let cur = new Date(gridStart)
      while (cur <= gridEnd) {
        const wd = cur.getDay()
        if (wd === 0) weeks.push([])
        const dateStr = fmt(cur)
        const count = counts[dateStr] || 0
        const cell = {
          date: dateStr,
          count,
          color: this.colorFor(count),
          title: `${dateStr}: ${count} ${this.tooltipUnit || ''}`.trim(),
        }
        weeks[weeks.length - 1].push(cell)
        if (cur.getDate() === 1) {
          monthMap[weeks.length - 1] = months[cur.getMonth()] || ''
        }
        cur.setDate(cur.getDate() + 1)
      }
      // 补齐最后一周
      const lastWeek = weeks[weeks.length - 1]
      if (lastWeek && lastWeek.length < 7) {
        while (lastWeek.length < 7) {
          lastWeek.push({ date: '', count: 0, color: 'transparent', title: '' })
        }
      }

      const monthLabels = []
      for (const wi in monthMap) {
        monthLabels.push({ left: Number(wi) * 14, label: monthMap[wi] })
      }

      this.weeks = weeks
      this.monthLabels = monthLabels
      this.dayLabels = dayNames
    },
  },
}
</script>

<style scoped>
.calendar-heatmap {
  overflow-x: auto;
}
.ch-body {
  display: flex;
}
.ch-days {
  display: flex;
  flex-direction: column;
  justify-content: space-around;
  margin-right: 6px;
  font-size: 10px;
  color: #767676;
}
.ch-day {
  height: 11px;
  line-height: 11px;
}
.ch-main {
  flex: 1;
}
.ch-months {
  position: relative;
  height: 16px;
  margin-bottom: 4px;
}
.ch-month {
  position: absolute;
  font-size: 10px;
  color: #767676;
}
.ch-grid {
  display: flex;
  gap: 3px;
}
.ch-week {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.ch-cell {
  width: 11px;
  height: 11px;
  border-radius: 2px;
}
.ch-legend {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  margin-top: 8px;
  font-size: 10px;
  color: #767676;
}
.ch-legend-cell {
  width: 11px;
  height: 11px;
  border-radius: 2px;
  margin: 0 2px;
}
.ch-legend-text {
  margin: 0 4px;
}
</style>
