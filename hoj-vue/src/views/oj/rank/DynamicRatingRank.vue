<template>
  <el-card class="rank-card">
    <template #header><div class="rank-title"><el-icon><Trophy /></el-icon><span class="panel-title">{{ $t(battle ? 'm.NavBar_Battle_Rank' : 'm.NavBar_Problem_Rank') }}</span></div></template>
    <v-chart :option="chartOption" autoresize class="rank-chart" />
    <el-alert :title="$t(battle ? 'm.Ladder_Rules' : 'm.Problem_Rating_Rules')" type="info" :closable="false" />
    <div class="rank-toolbar">
      <el-input v-model="keyword" clearable :placeholder="$t('m.PK_Search_Placeholder')" @keyup.enter="load(1)" @clear="load(1)" />
      <el-button @click="load(1)">{{ $t('m.Battle_Search') }}</el-button>
      <span v-if="calculatedAt">{{ $t('m.Rating_Updated') }} {{ $localtime(calculatedAt) }}</span>
    </div>
    <el-alert v-if="failed" :title="$t('m.Presence_refresh_failed')" type="warning" :closable="false" />
    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="rank" label="#" width="70" />
      <el-table-column :label="$t('m.User')" min-width="220">
        <template #default="{ row }">
          <Avatar :username="row.username" :src="row.avatar" :gender="row.gender" :size="30" :inline="true" class="user-avatar" />
          <router-link :to="{ name: 'UserHome', query: { uid: row.uid } }" class="user-link">{{ row.username }}</router-link>
          <PresenceBadge :uid="row.uid" />
          <el-tag v-if="row.titleName" size="small" effect="dark" :color="row.titleColor">{{ row.titleName }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="$t(battle ? 'm.Ladder_Score' : 'm.Problem_Rating_Total')" min-width="130">
        <template #default="{ row }">{{ battle ? formatScore(row.rating) : row.rating }}</template>
      </el-table-column>
      <el-table-column v-if="battle" prop="ratedCount" :label="$t('m.Ladder_Rated_Count')" min-width="100" />
      <el-table-column v-if="battle" :label="$t('m.Status')" min-width="100">
        <template #default="{ row }">{{ $t(row.provisional ? 'm.Ladder_Provisional' : 'm.Ladder_Established') }}</template>
      </el-table-column>
      <el-table-column v-if="!battle" prop="solvedCount" :label="$t('m.Rating_Solved')" min-width="100" />
      <el-table-column v-if="!battle" prop="countedCount" :label="$t('m.Rating_Counted')" min-width="100" />
    </el-table>
    <el-pagination class="rank-pagination" layout="prev, pager, next" :current-page="page" :page-size="limit" :total="total" @current-change="load" />
  </el-card>
</template>
<script>
import api from '@/common/api';
import { formatLadderScore } from '@/common/pkScore';
import Avatar from '@/components/common/Avatar.vue';
import PresenceBadge from '@/components/oj/common/PresenceBadge.vue';
import VChart from 'vue-echarts';
import 'echarts';
import { Trophy } from '@element-plus/icons-vue';
export default {
  name: 'DynamicRatingRank',
  props: { battle: Boolean },
  components: { Avatar, PresenceBadge, VChart, Trophy },
  data: () => ({ rows: [], page: 1, limit: 30, total: 0, loading: false, failed: false, keyword: '', calculatedAt: null, requestVersion: 0 }),
  mounted() { this.load(1); },
  beforeUnmount() { this.requestVersion++; },
  methods: {
    formatScore: formatLadderScore,
    async load(page) {
      const version = ++this.requestVersion;
      this.page = page; this.loading = true; this.failed = false;
      try {
        const { data } = await api.getUnifiedRank(this.battle ? 'battles' : 'problems', page, this.limit, this.keyword);
        if (version !== this.requestVersion) return;
        this.rows = data.data.page.records; this.total = data.data.page.total; this.calculatedAt = data.data.calculatedAt;
      } catch { if (version === this.requestVersion) { this.failed = true; this.rows = []; this.total = 0; } }
      finally { if (version === this.requestVersion) this.loading = false; }
    },
  },
  computed: {
    chartOption() {
      return {
        tooltip: { trigger: 'axis' },
        grid: { left: 45, right: 20, top: 20, bottom: 45, containLabel: true },
        xAxis: { type: 'category', data: this.rows.slice(0, 10).map(row => row.username), axisLabel: { hideOverlap: true } },
        yAxis: { type: 'value', minInterval: 1 },
        series: [{ type: 'bar', name: this.$t(this.battle ? 'm.Ladder_Score' : 'm.Problem_Rating_Total'), data: this.rows.slice(0, 10).map(row => row.rating), barMaxWidth: 70 }],
      };
    },
  },
};
</script>
<style scoped>
.rank-card { margin-bottom: 18px; }
.rank-title { display: flex; align-items: center; gap: 8px; }
.rank-chart { height: 300px; width: 100%; margin-bottom: 12px; }
.rank-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin: 16px 0; }
.rank-toolbar .el-input { max-width: 260px; }
.rank-toolbar span { color: #909399; font-size: 12px; }
.rank-pagination { margin-top: 20px; }
.user-avatar { margin-right: 5px; vertical-align: middle; }
.user-link { margin: 0 6px; color: #2d8cf0; }
</style>
