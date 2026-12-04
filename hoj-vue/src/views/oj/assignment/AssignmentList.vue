<template>
  <el-card class="container">
    <template #header><div >
      <span class="panel-title home-title">{{ $t('m.Assignment_My_List') }}</span>
    </div></template>
    <el-empty v-if="!isAuthenticated" :description="$t('m.Assignment_Login')">
      <el-button type="primary" @click="$store.dispatch('changeModalStatus', { visible: true, mode: 'Login' })">{{ $t('m.NavBar_Login') }}</el-button>
    </el-empty>
    <template v-else>
    <el-table :data="assignmentList" v-loading="loading" style="width: 100%">
      <el-table-column :label="$t('m.Assignment_Title')" min-width="220">
        <template v-slot="{ row }">
          <el-link type="primary" @click="toDetail(row.id)">{{ row.title }}</el-link>
          <el-tag
            v-if="isRequiredUnfinished(row)"
            type="danger"
            size="small"
            effect="dark"
            style="margin-left: 8px"
            >{{ $t('m.Assignment_Required_Badge') }}</el-tag
          >
        </template>
      </el-table-column>

      <el-table-column
        :label="$t('m.Assignment_Status')"
        min-width="110"
        align="center"
      >
        <template v-slot="{ row }">
          <el-tag v-if="row.completed" type="success">{{
            $t('m.Assignment_Completed')
          }}</el-tag>
          <el-tag v-else type="warning">{{
            $t('m.Assignment_Unfinished')
          }}</el-tag>
        </template>
      </el-table-column>

      <el-table-column
        :label="$t('m.Assignment_Required')"
        min-width="90"
        align="center"
      >
        <template v-slot="{ row }">
          <el-tag :type="row.isRequired ? 'danger' : 'info'" size="small">{{
            row.isRequired
              ? $t('m.Assignment_Required')
              : $t('m.Assignment_Optional')
          }}</el-tag>
        </template>
      </el-table-column>

      <el-table-column
        :label="$t('m.Assignment_Progress')"
        min-width="150"
        align="center"
      >
        <template v-slot="{ row }">
          <el-progress
            :text-inside="true"
            :stroke-width="20"
            :percentage="progressPercent(row)"
          ></el-progress>
        </template>
      </el-table-column>

      <el-table-column
        :label="$t('m.Assignment_Problem_Count')"
        prop="problemCount"
        min-width="80"
        align="center"
      ></el-table-column>

      <el-table-column
        :label="$t('m.Assignment_Deadline')"
        min-width="150"
        align="center"
      >
        <template v-slot="{ row }">
          <el-tooltip v-if="row.endTime" :content="$localtime(row.endTime)" placement="top">
            <span>{{ $fromNow(row.endTime) }}</span>
          </el-tooltip>
          <span v-else>—</span>
        </template>
      </el-table-column>

      <el-table-column
        :label="$t('m.Assignment_Creator')"
        prop="creatorUsername"
        min-width="100"
        align="center"
      ></el-table-column>
    </el-table>

    <div v-if="!loading && assignmentList.length === 0" class="empty">
      {{ $t('m.Assignment_Empty') }}
    </div>

    <Pagination
      :total="total"
      :pageSize="limit"
      @on-change="changePage"
      v-model:current="currentPage"
    ></Pagination>
    </template>
  </el-card>
</template>

<script>
import api from '@/common/api';
import { mapGetters } from 'vuex';
import Pagination from '@/components/oj/common/Pagination';
export default {
  name: 'AssignmentList',
  components: {
    Pagination,
  },
  data() {
    return {
      assignmentList: [],
      total: 0,
      currentPage: 1,
      limit: 15,
      loading: false,
      requestVersion: 0,
    };
  },
  computed: {
    ...mapGetters(['isAuthenticated', 'userInfo']),
    currentUserUid() {
      return this.isAuthenticated ? this.userInfo.uid : null;
    },
  },
  watch: {
    currentUserUid: {
      immediate: true,
      handler() {
        this.requestVersion++;
        this.assignmentList = [];
        this.total = 0;
        this.currentPage = 1;
        this.loading = false;
        if (this.currentUserUid) this.getList();
      },
    },
  },
  beforeUnmount() {
    this.requestVersion++;
  },
  methods: {
    getList() {
      if (!this.currentUserUid) return;
      const version = ++this.requestVersion;
      this.loading = true;
      api.getAssignmentList(this.currentPage, this.limit).then(
        (res) => {
          if (version !== this.requestVersion) return;
          this.assignmentList = res.data.data.records;
          this.total = res.data.data.total;
          this.loading = false;
        },
        () => {
          if (version !== this.requestVersion) return;
          this.loading = false;
        }
      );
    },
    changePage(page) {
      this.currentPage = page;
      this.getList();
    },
    toDetail(aid) {
      this.$router.push({
        name: 'AssignmentDetails',
        params: { assignmentID: aid },
      });
    },
    isRequiredUnfinished(row) {
      return row.isRequired === 1 && !row.completed;
    },
    progressPercent(row) {
      if (!row.problemCount) {
        return 0;
      }
      return Math.round(((row.acceptedCount || 0) / row.problemCount) * 100);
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
