<template>
  <el-card class="container" v-loading="loading">
    <template #header><div >
      <span class="panel-title home-title">{{ $t('m.Assignment_Problem_List') }}</span>
    </div></template>
    <el-alert
      v-if="isPreview"
      type="info"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
      >{{ $t('m.Assignment_Preview_Notice') }}</el-alert
    >
    <el-table :data="problemList" style="width: 100%">
      <el-table-column label="" width="50" align="center">
        <template v-slot="{ row }">
          <el-tooltip
            v-if="!isPreview"
            :content="row.status === 1 ? $t('m.Assignment_AC') : $t('m.Assignment_Not_AC')"
            placement="top"
          >
            <el-icon
              
              :style="row.status === 1 ? 'color:#19be6b;font-weight:600' : 'color:#c0c4cc'"
            ><Check /></el-icon>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column :label="$t('m.Assignment_Display_ID')" width="90">
            <template v-slot="{ $index }">{{ assignmentLabel($index) }}</template>
          </el-table-column>
          <el-table-column :label="$t('m.Problem_ID')" min-width="90">
        <template v-slot="{ row }">{{ row.problemId }}</template>
      </el-table-column>
      <el-table-column :label="$t('m.Title')" min-width="220" show-overflow>
        <template v-slot="{ row }">
          <el-link type="primary" @click="toProblem(row)">{{ row.title }}</el-link>
          <el-tag
            v-if="isPreview && row.auth === 2"
            size="small"
            type="warning"
            style="margin-left: 4px"
            >{{ $t('m.Assignment_Hidden_Problem_Warning') }}</el-tag
          >
        </template>
      </el-table-column>
      <el-table-column :label="$t('m.Level')" min-width="100" align="center">
        <template v-slot="{ row }">
          <span
            class="el-tag el-tag--small"
            :style="getLevelColor(row.difficulty)"
            >{{ getLevelName(row.difficulty) }}</span
          >
        </template>
      </el-table-column>
    </el-table>

    <div v-if="!loading && problemList.length === 0" class="empty">
      {{ $t('m.Assignment_Empty') }}
    </div>
  </el-card>
</template>

<script>
import api from '@/common/api';
import utils from '@/common/utils';
import { assignmentLabel } from '@/common/assignment';
export default {
  name: 'AssignmentProblemList',
  data() {
    return {
      problemList: [],
      access: {},
      loading: false,
    };
  },
  created() {
    this.getList();
  },
  computed: {
    isPreview() {
      return this.access.mode === 'PREVIEW';
    },
  },
  methods: {
    assignmentLabel,
    getList() {
      this.loading = true;
      api.getAssignmentProblemList(this.$route.params.assignmentID).then(
        (res) => {
          let data = res.data.data || {};
          this.problemList = data.problemList || [];
          this.access = data.access || {};
          this.loading = false;
        },
        () => {
          this.loading = false;
        }
      );
    },
    toProblem(row) {
      this.$router.push({
        name: 'AssignmentFullProblemDetails',
        params: {
          assignmentID: this.$route.params.assignmentID,
          problemID: row.problemId,
        },
      });
    },
    getLevelColor(difficulty) {
      return utils.getLevelColor(difficulty);
    },
    getLevelName(difficulty) {
      return utils.getLevelName(difficulty);
    },
  },
};
</script>

<style scoped>
.container {
  margin-bottom: 20px;
}
.container .empty {
  text-align: center;
  padding: 60px 0;
  color: #909399;
}
</style>
