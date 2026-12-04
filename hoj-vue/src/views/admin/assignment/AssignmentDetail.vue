<template>
  <div class="view">
    <el-card v-loading="loading">
      <template #header>
        <div class="header">
          <div class="header-left">
            <el-button :icon="$icons.Back" size="small" @click="goBack"></el-button>
            <span class="panel-title home-title">{{ assignment.title || $t('m.Assignment_Detail') }}</span>
            <el-tag
              v-if="assignment.id"
              size="small"
              :type="assignment.isRequired ? 'danger' : 'info'"
              style="margin-left: 8px"
            >{{ assignment.isRequired ? $t('m.Assignment_Required') : $t('m.Assignment_Optional') }}</el-tag>
            <el-tag
              v-if="assignment.status != null"
              size="small"
              effect="dark"
              :type="assignment.status == ASSIGNMENT_STATUS.DRAFT ? 'info' : 'success'"
              style="margin-left: 8px"
            >{{ assignment.status == ASSIGNMENT_STATUS.DRAFT ? $t('m.Assignment_Draft') : $t('m.Assignment_Published') }}</el-tag>
          </div>
          <div>
            <el-button
              v-if="isWritable"
              type="primary"
              size="small"
              :icon="$icons.Edit"
              @click="goEdit"
            >{{ $t('m.Edit') }}</el-button>
          </div>
        </div>
      </template>

      <div v-if="assignment.id" class="meta">
        <span>{{ $t('m.Assignment_Creator') }}：{{ assignment.creatorUsername }}</span>
        <span v-if="assignment.startTime">{{ $t('m.Assignment_Start_Time') }}：{{ $localtime(assignment.startTime) }}</span>
        <span v-if="assignment.endTime">{{ $t('m.Assignment_Deadline') }}：{{ $localtime(assignment.endTime) }}</span>
        <span>{{ $t('m.Assignment_Problem_Count') }}：{{ problems.length }}</span>
        <span>{{ $t('m.Assignment_Student_Count') }}：{{ students.length }}</span>
      </div>

      <el-tabs v-model="activeTab">
        <el-tab-pane :label="$t('m.Assignment_Student_Progress')" name="progress">
          <el-table :data="students" border stripe v-if="students.length" style="width: 100%">
            <el-table-column prop="username" :label="$t('m.User')" min-width="130" show-overflow></el-table-column>
            <el-table-column prop="realname" :label="$t('m.RealName')" min-width="110" show-overflow></el-table-column>
            <el-table-column :label="$t('m.Assignment_Accepted_Count')" width="130" align="center">
              <template #default="{ row }">{{ row.acceptedCount }} / {{ problems.length }}</template>
            </el-table-column>
            <el-table-column :label="$t('m.Assignment_Status')" width="110" align="center">
              <template #default="{ row }">
                <el-tag effect="dark" size="small" :type="row.status == 1 ? 'success' : 'info'">
                  {{ row.status == 1 ? $t('m.Assignment_Completed') : $t('m.Assignment_Unfinished') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="$t('m.Assignment_Finish_Time')" min-width="160">
              <template #default="{ row }">
                <span v-if="row.gmtFinish">{{ $localtime(row.gmtFinish) }}</span>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else :description="$t('m.Assignment_Matrix_Empty')"></el-empty>
        </el-tab-pane>

        <el-tab-pane :label="$t('m.Assignment_Completion_Matrix')" name="matrix">
          <div class="matrix-tips">
            <span class="legend"><span class="dot dot-ac"></span>{{ $t('m.Assignment_AC') }}</span>
            <span class="legend"><span class="dot dot-no"></span>{{ $t('m.Assignment_Not_AC') }}</span>
            <span class="legend-text">{{ $t('m.Assignment_Click_View_Submissions') }}</span>
          </div>
          <el-table
            v-if="problems.length"
            :data="problems"
            border
            style="width: 100%"
            :max-height="tableHeight"
          >
            <el-table-column :label="$t('m.Assignment_Problem_Number')" fixed="left" min-width="150" align="center">
              <template #default="{ row }">
                <el-link type="primary" @click="goProblemSubmissions(row)">
                  {{ row.problemId }} {{ row.title }}
                </el-link>
                <el-tag
                  v-if="row.auth === 2"
                  size="small"
                  type="warning"
                  style="margin-left: 4px"
                >{{ $t('m.Assignment_Hidden_Problem_Warning') }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="$t('m.Assignment_AC_Students')" width="100" align="center">
              <template #default="{ row }">
                <span :class="acCountClass(row.acCount)">{{ row.acCount }} / {{ students.length }}</span>
              </template>
            </el-table-column>
            <el-table-column
              v-for="stu in students"
              :key="stu.uid"
              :min-width="76"
              align="center"
            >
              <template #header>
                <el-tooltip effect="dark" placement="top">
                  <template #content>
                    <div>{{ stu.username }}</div>
                    <div v-if="stu.realname">{{ stu.realname }}</div>
                    <div>{{ $t('m.Assignment_Accepted_Count') }}: {{ stu.acceptedCount }} / {{ problems.length }}</div>
                  </template>
                  <span class="stu-header">{{ stu.username }}</span>
                </el-tooltip>
              </template>
              <template #default="{ row }">
                <el-tooltip effect="dark" placement="top" :disabled="!cell(row, stu)">
                  <template #content>
                    <div>{{ stu.username }} · {{ row.problemId }}</div>
                    <div>{{ $t('m.Assignment_Submit_Count') }}: {{ cellSubmitCount(row, stu) }}</div>
                    <div v-if="cell(row, stu) && cell(row, stu).lastSubmitTime">
                      {{ $t('m.Assignment_Last_Submit') }}: {{ $localtime(cell(row, stu).lastSubmitTime) }}
                    </div>
                  </template>
                  <el-link
                    :type="cellAccepted(row, stu) ? 'success' : 'danger'"
                    :underline="false"
                    @click="goCell(row, stu)"
                  >
                    <span class="cell-status" :class="cellAccepted(row, stu) ? 'status-ac' : 'status-no'">
                      {{ cellAccepted(row, stu) ? '✓' : '✗' }}
                    </span>
                  </el-link>
                </el-tooltip>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else :description="$t('m.Assignment_Matrix_Empty')"></el-empty>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script>
import api from '@/common/api';
import { ASSIGNMENT_STATUS } from '@/common/constants';
import { mapGetters } from 'vuex';
export default {
  name: 'AdminAssignmentDetail',
  data() {
    return {
      aid: null,
      assignment: {},
      problems: [],
      students: [],
      cellMap: {},
      loading: false,
      activeTab: 'progress',
      ASSIGNMENT_STATUS: {},
      tableHeight: 500,
    };
  },
  computed: {
    ...mapGetters(['isSuperAdmin', 'isAdminRole', 'isProblemAdmin']),
    isWritable() {
      return this.isSuperAdmin || (this.isAdminRole && !this.isProblemAdmin);
    },
  },
  created() {
    this.aid = this.$route.params.assignmentId;
    this.ASSIGNMENT_STATUS = Object.assign({}, ASSIGNMENT_STATUS);
    this.getData();
  },
  methods: {
    getData() {
      this.loading = true;
      Promise.all([
        api.admin_getAssignment(this.aid),
        api.admin_getAssignmentCompletionMatrix(this.aid),
      ])
        .then(([assignRes, matrixRes]) => {
          this.assignment = (assignRes.data.data && assignRes.data.data.assignment) || {};
          const matrixData = matrixRes.data.data || {};
          this.problems = matrixData.problems || [];
          this.students = matrixData.students || [];
          const matrix = matrixData.matrix || [];
          this.cellMap = {};
          matrix.forEach((cell) => {
            this.cellMap[cell.pid + '_' + cell.uid] = cell;
          });
          // 每道题的已 AC 人数
          this.problems.forEach((p) => {
            let ac = 0;
            this.students.forEach((s) => {
              const cell = this.cellMap[p.pid + '_' + s.uid];
              if (cell && cell.accepted === 1) {
                ac++;
              }
            });
            p.acCount = ac;
          });
          this.loading = false;
        })
        .catch(() => {
          this.loading = false;
        });
    },
    cellAccepted(problem, student) {
      const cell = this.cell(problem, student);
      return cell && cell.accepted === 1;
    },
    cell(problem, student) {
      return this.cellMap[problem.pid + '_' + student.uid];
    },
    cellSubmitCount(problem, student) {
      const cell = this.cell(problem, student);
      return cell ? cell.submitCount : 0;
    },
    acCountClass(acCount) {
      if (acCount === this.students.length && acCount > 0) {
        return 'ac-all';
      }
      if (acCount === 0) {
        return 'ac-none';
      }
      return 'ac-partial';
    },
    goBack() {
      this.$router.push({ name: 'admin-assignment-list' });
    },
    goEdit() {
      this.$router.push({ name: 'admin-edit-assignment', params: { assignmentId: this.aid } });
    },
    goProblemSubmissions(problem) {
      this.$router.push({
        name: 'SubmissionList',
        query: { aid: this.aid, problemID: problem.problemId },
      });
    },
    goCell(problem, student) {
      this.$router.push({
        name: 'SubmissionList',
        query: { aid: this.aid, problemID: problem.problemId, username: student.username },
      });
    },
  },
};
</script>

<style scoped>
.view {
  padding: 10px;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.header-left {
  display: flex;
  align-items: center;
}
.meta {
  margin-bottom: 12px;
}
.meta span {
  margin-right: 20px;
  color: #909399;
  font-size: 13px;
}
.matrix-tips {
  margin-bottom: 10px;
  font-size: 13px;
  color: #606266;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
}
.legend {
  display: inline-flex;
  align-items: center;
}
.legend-text {
  color: #909399;
}
.dot {
  display: inline-block;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  margin-right: 6px;
}
.dot-ac {
  background: #19be6b;
}
.dot-no {
  background: #f56c6c;
}
.stu-header {
  font-weight: 500;
}
.cell-status {
  font-size: 16px;
  font-weight: 600;
}
.status-ac {
  color: #19be6b;
}
.status-no {
  color: #f56c6c;
}
.ac-all {
  color: #19be6b;
  font-weight: 600;
}
.ac-partial {
  color: #e6a23c;
  font-weight: 600;
}
.ac-none {
  color: #f56c6c;
  font-weight: 600;
}
</style>
