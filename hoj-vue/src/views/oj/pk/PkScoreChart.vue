<template>
  <section class="pk-score-chart" v-loading="loading">
    <h3>{{ $t('m.PK_Score_Chart') }}</h3>
    <el-alert v-if="failed" :title="$t('m.Presence_refresh_failed')" type="warning" :closable="false">
      <el-button size="small" @click="load">{{ $t('m.Refresh') }}</el-button>
    </el-alert>
    <v-chart v-else-if="points.length" :option="option" autoresize class="score-chart" />
    <el-empty v-else-if="!loading" :description="$t('m.PK_History_Empty')" :image-size="60" />
  </section>
</template>

<script>
import VChart from 'vue-echarts';
import 'echarts';
import api from '@/common/api';
import { ladderChartPoints } from '@/common/pkScore';

export default {
  name: 'PkScoreChart',
  components: { VChart },
  props: { uid: { type: String, required: true } },
  data: () => ({ records: [], loading: false, failed: false, requestVersion: 0 }),
  computed: {
    points() { return ladderChartPoints(this.records); },
    option() {
      return {
        tooltip: { trigger: 'axis', valueFormatter: value => Number(value).toFixed(2) },
        grid: { left: 45, right: 20, top: 20, bottom: 55, containLabel: true },
        xAxis: { type: 'category', data: this.points.map(record =>
          `${this.$localtime(record.endTime)} #${record.matchId}`), axisLabel: { hideOverlap: true } },
        yAxis: { type: 'value', scale: true, minInterval: 1 },
        series: [{ name: this.$t('m.Ladder_Score'), type: 'line', smooth: false,
          data: this.points.map(record => record.after) }],
      };
    },
  },
  mounted() { this.load(); },
  beforeUnmount() { this.requestVersion++; },
  methods: {
    async load() {
      const version = ++this.requestVersion;
      this.loading = true;
      this.failed = false;
      try {
        const { data } = await api.getLadderHistory();
        if (version !== this.requestVersion) return;
        this.records = data.data || [];
      } catch {
        if (version === this.requestVersion) this.failed = true;
      } finally {
        if (version === this.requestVersion) this.loading = false;
      }
    },
  },
};
</script>

<style scoped>
.pk-score-chart { min-height: 120px; margin-bottom: 20px; }
.score-chart { height: 260px; width: 100%; }
</style>
