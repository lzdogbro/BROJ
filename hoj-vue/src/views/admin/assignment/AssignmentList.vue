<template>
  <div>
    <el-card>
      <template #header><div >
        <span class="panel-title home-title">{{ $t('m.Assignment_List') }}</span>
        <div class="filter-row">
          <span>
            <vxe-input
              v-model="keyword"
              :placeholder="$t('m.Enter_keyword')"
              type="search"
             
              @search-click="filterByKeyword"
              @keyup.enter="filterByKeyword"
            ></vxe-input>
          </span>
          <span>
            <el-button
              type="primary"
              size="small"
              @click="goCreateAssignment"
              :icon="$icons.Plus"
              >{{ $t('m.Create_Assignment') }}
            </el-button>
          </span>
        </div>
      </div></template>
      <vxe-table
        :loading="loading"
        ref="xTable"
        :data="assignmentList"
        auto-resize
        stripe
        align="center"
      >
        <vxe-table-column field="id" width="80" title="ID"></vxe-table-column>
        <vxe-table-column min-width="180" :title="$t('m.Title')">
          <template v-slot="{ row }">
            <span>{{ row.title }}</span>
            <el-tag
              size="small"
              effect="plain"
              :type="row.isRequired == 1 ? 'danger' : 'info'"
              style="margin-left:4px"
            >
              {{
                row.isRequired == 1
                  ? $t('m.Assignment_Required')
                  : $t('m.Assignment_Optional')
              }}
            </el-tag>
          </template>
        </vxe-table-column>
        <vxe-table-column width="140" :title="$t('m.Assignment_Status')">
          <template v-slot="{ row }">
            <el-tag
              effect="dark"
              :type="row.status == ASSIGNMENT_STATUS.DRAFT ? 'info' : 'success'"
            >
              {{
                row.status == ASSIGNMENT_STATUS.DRAFT
                  ? $t('m.Assignment_Draft')
                  : $t('m.Assignment_Published')
              }}
            </el-tag>
            <el-tag
              v-if="row.status == ASSIGNMENT_STATUS.PUBLISHED"
              size="small"
              effect="plain"
              :type="row.isEnded ? 'danger' : row.isRunning ? 'success' : 'info'"
              style="margin-left:4px"
            >
              {{
                row.isEnded
                  ? $t('m.Assignment_Ended')
                  : row.isRunning
                  ? $t('m.Assignment_Running')
                  : $t('m.Assignment_Not_Started')
              }}
            </el-tag>
          </template>
        </vxe-table-column>
        <vxe-table-column
          field="problemCount"
          width="90"
          :title="$t('m.Assignment_Problem_Count')"
        ></vxe-table-column>
        <vxe-table-column
          field="creatorUsername"
          min-width="100"
          :title="$t('m.Assignment_Creator')"
          show-overflow
        ></vxe-table-column>
        <vxe-table-column min-width="220" :title="$t('m.Info')">
          <template v-slot="{ row }">
            <p>{{ $t('m.Assignment_Start_Time') }}: {{ $localtime(row.startTime) }}</p>
            <p>{{ $t('m.Assignment_Deadline') }}: {{ $localtime(row.endTime) }}</p>
            <p>Created: {{ $localtime(row.gmtCreate) }}</p>
          </template>
        </vxe-table-column>
        <vxe-table-column min-width="230" :title="$t('m.Option')">
          <template v-slot="{ row }">
            <el-tooltip
              v-if="isProblemAdmin"
              effect="dark"
              :content="$t('m.Assignment_Detail')"
              placement="top"
            >
              <el-button
                :icon="$icons.View"
                size="small"
                @click="goPreview(row.id)"
                type="primary"
              ></el-button>
            </el-tooltip>
            <el-tooltip v-if="isWritable" effect="dark" :content="$t('m.Edit')" placement="top">
              <el-button
                :icon="$icons.Edit"
                size="small"
                @click="goEdit(row.id)"
                type="primary"
              ></el-button>
            </el-tooltip>
            <el-tooltip
              v-if="isWritable"
              effect="dark"
              :content="$t('m.Assignment_Completion_Stats')"
              placement="top"
            >
              <el-button
                :icon="$icons.DataAnalysis"
                size="small"
                @click="goDetail(row.id)"
                type="success"
              ></el-button>
            </el-tooltip>
            <el-tooltip
              v-if="isWritable && row.status == ASSIGNMENT_STATUS.DRAFT"
              effect="dark"
              :content="$t('m.Assignment_Publish')"
              placement="top"
            >
              <el-button
                :icon="$icons.Position"
                size="small"
                @click="openPublishDialog(row)"
                type="warning"
              ></el-button>
            </el-tooltip>
            <el-tooltip
              v-if="isWritable && row.status == ASSIGNMENT_STATUS.PUBLISHED"
              effect="dark"
              :content="$t('m.Assignment_Extend')"
              placement="top"
            >
              <el-button
                :icon="$icons.Clock"
                size="small"
                @click="openExtendDialog(row)"
                type="info"
              ></el-button>
            </el-tooltip>
            <el-tooltip v-if="isWritable" effect="dark" :content="$t('m.Delete')" placement="top">
              <el-button
                :icon="$icons.Delete"
                size="small"
                @click="deleteAssignment(row.id)"
                type="danger"
              ></el-button>
            </el-tooltip>
          </template>
        </vxe-table-column>
      </vxe-table>
      <div class="panel-options">
        <el-pagination
          class="page"
          layout="prev, pager, next"
          @current-change="currentChange"
          :page-size="pageSize"
          :total="total"
        >
        </el-pagination>
      </div>
    </el-card>

    <el-dialog
      :title="$t('m.Assignment_Publish')"
      v-model="publishDialogVisible"
      width="500px"
      :close-on-click-modal="false"
    >
      <el-form>
        <el-form-item :label="$t('m.Assignment_Student_Group')">
          <el-select
            v-model="publishForm.groupIdList"
            multiple
            style="width:100%"
            :placeholder="$t('m.Assignment_Student_Group')"
            @change="loadExcludeOptions"
          >
            <el-option
              v-for="group in groupList"
              :key="group.id"
              :label="group.name"
              :value="group.id"
            ></el-option>
          </el-select>
        </el-form-item>
        <el-form-item :label="$t('m.Assignment_Extra_User')">
          <el-select
            v-model="publishForm.extraUidList"
            multiple
            filterable
            remote
            :reserve-keyword="false"
            style="width:100%"
            :remote-method="searchExtraUser"
            :loading="extraUserLoading"
            :placeholder="$t('m.Assignment_Extra_User')"
          >
            <el-option
              v-for="u in extraUserOptions"
              :key="u.uid"
              :label="u.username"
              :value="u.uid"
            ></el-option>
          </el-select>
        </el-form-item>
        <el-form-item :label="$t('m.Assignment_Exclude_User')">
          <el-select
            v-model="publishForm.excludeUidList"
            multiple
            filterable
            style="width:100%"
            :placeholder="$t('m.Assignment_Exclude_User_Placeholder')"
          >
            <el-option
              v-for="u in excludeUserOptions"
              :key="u.uid"
              :label="u.username"
              :value="u.uid"
            ></el-option>
          </el-select>
        </el-form-item>
        <el-form-item style="text-align:center">
          <el-button type="primary" @click="confirmPublish" :loading="publishLoading">{{
            $t('m.Assignment_Publish')
          }}</el-button>
        </el-form-item>
      </el-form>
    </el-dialog>

    <el-dialog
      :title="$t('m.Assignment_Extend')"
      v-model="extendDialogVisible"
      width="400px"
      :close-on-click-modal="false"
    >
      <el-form>
        <el-form-item :label="$t('m.Assignment_Deadline')" required>
          <el-date-picker
            v-model="extendForm.endTime"
            type="datetime"
            style="width:100%"
            :placeholder="$t('m.Assignment_Extend_Tips')"
          ></el-date-picker>
        </el-form-item>
        <el-form-item style="text-align:center">
          <el-button type="primary" @click="confirmExtend" :loading="extendLoading">{{
            $t('m.OK')
          }}</el-button>
        </el-form-item>
      </el-form>
    </el-dialog>

  </div>
</template>

<script>
import api from '@/common/api';
import { ASSIGNMENT_STATUS } from '@/common/constants';
import { mapGetters } from 'vuex';
import myMessage from '@/common/message';
export default {
  name: 'AdminAssignmentList',
  data() {
    return {
      pageSize: 10,
      total: 0,
      assignmentList: [],
      keyword: '',
      loading: false,
      currentPage: 1,
      ASSIGNMENT_STATUS: {},
      publishDialogVisible: false,
      publishLoading: false,
      publishForm: {
        id: null,
        groupIdList: [],
        extraUidList: [],
        excludeUidList: [],
      },
      groupList: [],
      extraUserOptions: [],
      extraUserLoading: false,
      excludeUserOptions: [],
      extendDialogVisible: false,
      extendLoading: false,
      extendForm: {
        id: null,
        endTime: null,
      },
    };
  },
  computed: {
    ...mapGetters(['isSuperAdmin', 'isAdminRole', 'isProblemAdmin']),
    isWritable() {
      return this.isSuperAdmin || (this.isAdminRole && !this.isProblemAdmin);
    },
  },
  mounted() {
    this.ASSIGNMENT_STATUS = Object.assign({}, ASSIGNMENT_STATUS);
    this.getAssignmentList(this.currentPage);
  },
  watch: {
    $route() {
      let refresh = this.$route.query.refresh == 'true' ? true : false;
      if (refresh) {
        this.getAssignmentList(1);
      }
    },
  },
  methods: {
    currentChange(page) {
      this.currentPage = page;
      this.getAssignmentList(page);
    },
    getAssignmentList(page) {
      this.loading = true;
      api.admin_getAssignmentList(page, this.pageSize, this.keyword).then(
        (res) => {
          this.loading = false;
          this.total = res.data.data.total;
          this.assignmentList = res.data.data.records;
        },
        () => {
          this.loading = false;
        }
      );
    },
    filterByKeyword() {
      this.currentChange(1);
    },
    goCreateAssignment() {
      this.$router.push({ name: 'admin-create-assignment' });
    },
    goEdit(id) {
      this.$router.push({ name: 'admin-edit-assignment', params: { assignmentId: id } });
    },
    goPreview(id) {
      this.$router.push({ name: 'AssignmentDetails', params: { assignmentID: id } });
    },
    goDetail(id) {
      this.$router.push({ name: 'admin-assignment-detail', params: { assignmentId: id } });
    },
    deleteAssignment(id) {
      this.$msgbox.confirm(this.$i18n.t('m.Assignment_Delete_Tips'), 'Tips', {
        confirmButtonText: this.$i18n.t('m.OK'),
        cancelButtonText: this.$i18n.t('m.Cancel'),
        type: 'warning',
      }).then(() => {
        api.admin_deleteAssignment(id).then((res) => {
          myMessage.success(this.$i18n.t('m.Delete_successfully'));
          this.currentChange(1);
        });
      });
    },
    openPublishDialog(row) {
      this.publishForm = {
        id: row.id,
        groupIdList: [],
        extraUidList: [],
        excludeUidList: [],
      };
      this.extraUserOptions = [];
      this.excludeUserOptions = [];
      this.publishDialogVisible = true;
      this.getGroupList();
    },
    getGroupList() {
      api.admin_getStudentGroupList().then((res) => {
        this.groupList = res.data.data || [];
      });
    },
    searchExtraUser(query) {
      if (!query) {
        this.extraUserOptions = [];
        return;
      }
      this.extraUserLoading = true;
      api.admin_getUserList(1, 20, query, false).then(
        (res) => {
          this.extraUserLoading = false;
          this.extraUserOptions = res.data.data.records || [];
        },
        () => {
          this.extraUserLoading = false;
        }
      );
    },
    loadExcludeOptions() {
      if (!this.publishForm.groupIdList || this.publishForm.groupIdList.length === 0) {
        this.excludeUserOptions = [];
        this.publishForm.excludeUidList = [];
        return;
      }
      let tasks = this.publishForm.groupIdList.map((gid) =>
        api.admin_getStudentGroupUserList(gid)
      );
      Promise.all(tasks)
        .then((results) => {
          let map = new Map();
          results.forEach((res) => {
            (res.data.data || []).forEach((u) => {
              if (!map.has(u.uid)) {
                map.set(u.uid, { uid: u.uid, username: u.username });
              }
            });
          });
          this.excludeUserOptions = Array.from(map.values());
          let validUids = new Set(this.excludeUserOptions.map((u) => u.uid));
          this.publishForm.excludeUidList = this.publishForm.excludeUidList.filter((uid) =>
            validUids.has(uid)
          );
        })
        .catch(() => {});
    },
    confirmPublish() {
      if (
        (!this.publishForm.groupIdList || this.publishForm.groupIdList.length === 0) &&
        (!this.publishForm.extraUidList || this.publishForm.extraUidList.length === 0)
      ) {
        myMessage.warning(this.$i18n.t('m.Assignment_No_Target'));
        return;
      }
      this.publishLoading = true;
      api
        .admin_publishAssignment({
          id: this.publishForm.id,
          groupIdList: this.publishForm.groupIdList,
          extraUidList: this.publishForm.extraUidList,
          excludeUidList: this.publishForm.excludeUidList,
        })
        .then((res) => {
          this.publishLoading = false;
          myMessage.success(this.$i18n.t('m.Assignment_Publish'));
          this.publishDialogVisible = false;
          this.currentChange(1);
        })
        .catch(() => {
          this.publishLoading = false;
        });
    },
    openExtendDialog(row) {
      this.extendForm = { id: row.id, endTime: null };
      this.extendDialogVisible = true;
    },
    confirmExtend() {
      if (!this.extendForm.endTime) {
        myMessage.warning(this.$i18n.t('m.Assignment_Extend_Tips'));
        return;
      }
      this.extendLoading = true;
      api
        .admin_extendAssignment({
          id: this.extendForm.id,
          endTime: this.extendForm.endTime,
        })
        .then((res) => {
          this.extendLoading = false;
          myMessage.success(this.$i18n.t('m.Update_Successfully'));
          this.extendDialogVisible = false;
          this.currentChange(1);
        })
        .catch(() => {
          this.extendLoading = false;
        });
    },
  },
};
</script>
<style scoped>
.filter-row {
  margin-top: 10px;
}
@media screen and (max-width: 768px) {
  .filter-row span {
    margin-right: 5px;
  }
  .filter-row span div {
    width: 80% !important;
  }
}
@media screen and (min-width: 768px) {
  .filter-row span {
    margin-right: 20px;
  }
}
.panel-options {
  margin-top: 10px;
}
</style>
