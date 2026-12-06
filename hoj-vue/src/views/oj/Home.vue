<template>
  <div>
    <GuideWelcome />
    <el-row :gutter="20">
      <el-col
        :md="15"
        :sm="24"
      >
        <el-card>
          <template #header><div
            
            class="content-center"
          >
            <span class="panel-title home-title welcome-title">{{ welcomeTitle }}</span>
          </div></template>
          <template v-if="!isAuthenticated">
            <el-carousel
              :interval="interval"
              :height="srcHight"
              class="img-carousel"
              arrow="always"
              indicator-position="outside"
            >
              <el-carousel-item
                v-for="(item, index) in carouselImgList"
                :key="index"
              >
                <el-image
                  :src="item.url"
                  fit="fill"
                >
                  <template #error><div

                    class="image-slot"
                  >
                    <el-icon ><Picture /></el-icon>
                  </div></template>
                </el-image>
              </el-carousel-item>
            </el-carousel>
          </template>
          <div v-else class="todo-panel" v-loading="todoLoading">
            <template v-if="todoItems.length">
              <div class="section-header">
                <div class="section-tip"><el-icon><Bell /></el-icon> 作业</div>
                <el-link type="info" class="section-more" @click.stop="$router.push('/assignment')">查看全部 →</el-link>
              </div>
              <div class="todo-grid">
                <div
                  v-for="item in todoItems"
                  :key="item.key"
                  class="todo-card"
                  @click="openTodo(item)"
                >
                  <div class="todo-card-header">
                    <el-tag size="small" :type="item.kind === 'push' ? 'danger' : 'warning'">{{ item.kind === 'push' ? '推送题目' : '作业' }}</el-tag>
                    <span v-if="item.progress != null" class="todo-card-progress">{{ item.progress }}</span>
                  </div>
                  <div class="todo-card-title">{{ item.title }}</div>
                  <div v-if="item.deadline" class="todo-card-deadline">截止 {{ $localtime(item.deadline, 'MM-DD HH:mm') }}</div>
                </div>
              </div>
            </template>
            <div class="section-header">
              <div class="section-tip"><el-icon><MagicStick /></el-icon> 推荐题目</div>
              <el-link type="info" class="section-more" @click.stop="loadRecommendations(true)">换一批 →</el-link>
            </div>
            <div v-if="recommendations.length" class="recommend-grid">
              <div
                v-for="item in recommendations"
                :key="item.id"
                class="recommend-card"
                @click="goRecommendedProblem(item)"
              >
                <div class="rc-id">{{ item.problemId }}</div>
                <div class="rc-title">{{ item.title || item.problemId }}</div>
                <div class="rc-meta">
                  <el-tag size="small" effect="plain" type="info">{{ item.difficultyText || '推荐' }}</el-tag>
                  <span class="rc-go">去挑战 →</span>
                </div>
              </div>
            </div>
            <div v-else class="todo-none">暂时没有推荐题目</div>
          </div>
        </el-card>
        <Announcements class="card-top"></Announcements>
        <SubmissionStatistic class="card-top"></SubmissionStatistic>
        <el-card class="card-top">
          <template #header><div
            
            class="clearfix"
          >
            <span class="panel-title home-title">
              <el-icon ><MagicStick /></el-icon> {{
              $t('m.Latest_Problem')
            }}</span>
          </div></template>
          <vxe-table
            border="inner"
            highlight-hover-row
            stripe
            :loading="loading.recentUpdatedProblemsLoading"
            auto-resize
            :data="recentUpdatedProblems"
            @cell-click="goProblem"
          >
            <vxe-table-column
              field="problemId"
              :title="$t('m.Problem_ID')"
              min-width="100"
              show-overflow
              align="center"
            >
            </vxe-table-column>
            <vxe-table-column
              field="title"
              :title="$t('m.Title')"
              show-overflow
              min-width="130"
              align="center"
            >
            </vxe-table-column>
            <vxe-table-column
              field="gmtModified"
              :title="$t('m.Recent_Update')"
              show-overflow
              min-width="96"
              align="center"
            >
              <template v-slot="{ row }">
                <el-tooltip
                  :content="$localtime(row.gmtModified)"
                  placement="top"
                >
                  <span>{{ $fromNow(row.gmtModified) }}</span>
                </el-tooltip>
              </template>
            </vxe-table-column>

          </vxe-table>
        </el-card>
      </el-col>
      <el-col
        :md="9"
        :sm="24"
        class="phone-margin"
      >
        <template v-if="contests.length">
          <el-card>
            <template #header><div
              
              class="clearfix title content-center"
            >
              <div class="home-title home-contest">
                <el-icon ><Trophy /></el-icon> {{ $t('m.Recent_Contest') }}
              </div>
            </div></template>
            <el-card
              shadow="hover"
              v-for="(contest, index) in contests"
              :key="index"
              class="contest-card"
              :class="
                contest.status == 0
                  ? 'contest-card-running'
                  : 'contest-card-schedule'
              "
            >
              <template #header><div
                
                class="clearfix contest-header"
              >
                <a
                  class="contest-title"
                  @click="goContest(contest.id)"
                >{{
                  contest.title
                }}</a>
                <div class="contest-status">
                  <el-tag
                    effect="dark"
                   
                    :color="CONTEST_STATUS_REVERSE[contest.status]['color']"
                  >
                    <i
                      class="fa fa-circle"
                      aria-hidden="true"
                    ></i>
                    {{
                      $t('m.' + CONTEST_STATUS_REVERSE[contest.status]['name'])
                    }}
                  </el-tag>
                </div>
              </div></template>
              <div class="contest-type-auth">
                <template v-if="contest.type == 0">
                  <el-button
                    :type="'primary'"
                    round
                    @click="goContestList(contest.type)"
                    size="small"
                    style="margin-right: 10px;"
                  ><i class="fa fa-trophy"></i>
                    {{ $parseContestType(contest.type) }}
                  </el-button>
                </template>
                <template v-else>
                  <el-tooltip
                    :content="
                      $t('m.Contest_Rank') +
                        '：' +
                        (contest.oiRankScoreType == 'Recent'
                          ? $t(
                              'm.Based_on_The_Recent_Score_Submitted_Of_Each_Problem'
                            )
                          : $t(
                              'm.Based_on_The_Highest_Score_Submitted_For_Each_Problem'
                            ))
                    "
                    placement="top"
                  >
                    <el-button
                      :type="'warning'"
                      round
                      @click="goContestList(contest.type)"
                      size="small"
                      style="margin-right: 10px;"
                    ><i class="fa fa-trophy"></i>
                      {{ $parseContestType(contest.type) }}
                    </el-button>
                  </el-tooltip>
                </template>
                <el-tooltip
                  :content="$t('m.' + CONTEST_TYPE_REVERSE[contest.auth].tips)"
                  placement="top"
                  effect="light"
                >
                  <el-tag
                    :type="CONTEST_TYPE_REVERSE[contest.auth]['color']"
                   
                    effect="plain"
                  >
                    {{ $t('m.' + CONTEST_TYPE_REVERSE[contest.auth]['name']) }}
                  </el-tag>
                </el-tooltip>
              </div>
              <ul class="contest-info">
                <li>
                  <el-button
                    type="primary"
                    round
                    size="small"
                    style="margin-top: 4px;"
                  ><i class="fa fa-calendar"></i>
                    {{ $localtime(contest.startTime, 'MM-DD HH:mm') }}
                  </el-button>
                </li>
                <li>
                  <el-button
                    type="success"
                    round
                    size="small"
                    style="margin-top: 4px;"
                  ><i class="fa fa-clock-o"></i>
                    {{ getDuration(contest.startTime, contest.endTime) }}
                  </el-button>
                </li>
                <li>
                  <el-button
                    size="small"
                    round
                    plain
                    v-if="contest.count != null"
                  >
                    <el-icon
                      
                      style="color:rgb(48, 145, 242);"
                    ><UserFilled /></el-icon>x{{ contest.count }}
                  </el-button>
                </li>
              </ul>
            </el-card>
          </el-card>
        </template>
        <el-card :class="contests.length ? 'card-top' : ''">
          <template #header><div
            
            class="clearfix"
          >
            <span class="panel-title home-title">
              <el-icon ><DataLine /></el-icon> {{ $t('m.Recent_7_Days_AC_Rank')}}
            </span>
          </div></template>
          <vxe-table
            border="inner"
            stripe
            auto-resize
            align="center"
            :data="recentUserACRecord"
            height="726px"
            :loading="loading.recent7ACRankLoading"
          >
            <vxe-table-column
              type="seq"
              min-width="50"
              :title="$t('m.Rank')"
            >
              <template v-slot="{ rowIndex }">
                <span :class="getRankTagClass(rowIndex)">{{ rowIndex + 1 }}
                </span>
                <span :class="'cite no' + rowIndex"></span>
              </template>
            </vxe-table-column>
            <vxe-table-column
              field="username"
              :title="$t('m.Username')"
              min-width="200"
              align="left"
            >
              <template v-slot="{ row }">
                <avatar
                  :username="row.username"
                  :inline="true"
                  :size="25"
                  color="#FFF"
                  :src="row.avatar"
                  :gender="row.gender"
                  class="user-avatar"
                ></avatar>
                <a
                  @click="goUserHome(row.username, row.uid)"
                  style="color:#2d8cf0;"
                >{{ row.username }}</a>
                <span
                  style="margin-left:2px"
                  v-if="row.titleName"
                >
                  <el-tag
                    effect="dark"
                    size="small"
                    :color="row.titleColor"
                  >
                    {{ row.titleName }}
                  </el-tag>
                </span>
              </template>
            </vxe-table-column>
            <vxe-table-column
              field="ac"
              :title="$t('m.AC_Count')"
              min-width="50"
              align="left"
            >
            </vxe-table-column>
          </vxe-table>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script>
import time from "@/common/time";
import api from "@/common/api";
import {
  CONTEST_STATUS_REVERSE,
  CONTEST_TYPE_REVERSE,
} from "@/common/constants";
import { mapState, mapGetters } from "vuex";
import Avatar from '@/components/common/Avatar.vue';
import myMessage from "@/common/message";
import home1 from '@/assets/home1.jpeg';
import Announcements from "@/components/oj/common/Announcements.vue";
import GuideWelcome from "@/components/oj/guide/GuideWelcome.vue";
import SubmissionStatistic from "@/components/oj/home/SubmissionStatistic.vue";
export default {
  name: "home",
  components: {
    GuideWelcome,
    Announcements,
    SubmissionStatistic,
    Avatar,
  },
  data() {
    return {
      interval: 5000,
      carouselImgList: [
        {
          url: home1,
        },
      ],
      todoItems: [],
      recommendations: [],
      todoLoading: false,
      recentUpdatedProblems: [],
      recentUserACRecord: [],
      CONTEST_STATUS_REVERSE: {},
      CONTEST_TYPE_REVERSE: {},
      contests: [],
      loading: {
        recent7ACRankLoading: false,
        recentUpdatedProblemsLoading: false,
        recentContests: false,
      },
      srcHight: "440px",
    };
  },
  mounted() {
    let screenWidth = window.screen.width;
    if (screenWidth < 768) {
      this.srcHight = "200px";
    } else {
      this.srcHight = "440px";
    }
    this.CONTEST_STATUS_REVERSE = Object.assign({}, CONTEST_STATUS_REVERSE);
    this.CONTEST_TYPE_REVERSE = Object.assign({}, CONTEST_TYPE_REVERSE);
    this.getHomeCarousel();
    this.loadTodos();
    this.getRecentContests();
    this.getRecent7ACRank();
    this.getRecentUpdatedProblemList();
  },
  methods: {
    getHomeCarousel() {
      api.getHomeCarousel().then((res) => {
        if (res.data.data != null && res.data.data.length > 0) {
          this.carouselImgList = res.data.data;
        }
      });
    },
    loadTodos() {
      if (!this.isAuthenticated) return;
      this.todoLoading = true;
      const assignmentRequest = this.isAdminRole
        ? api.admin_getAssignmentList(1, 10)
        : api.getAssignmentList(1, 10);
      Promise.all([assignmentRequest, api.getProblemPushTodos()]).then(([assignments, pushes]) => {
        let rows = assignments.data.data.records || [];
        if (this.isAdminRole) {
          // 管理员只看自己布置的作业
          rows = rows.filter(x => x.creatorUsername === this.userInfo.username);
          this.todoItems = rows.filter(x => x.status === 1 || x.isRunning || x.isEnded).slice(0, 5).map(x => ({ key: `a-${x.id}`, id: x.id, title: x.title, deadline: x.endTime, progress: x.completionRate != null ? `${x.completionRate}%` : '查看完成情况', kind: 'assignment', route: 'admin-assignment' }));
        } else {
          this.todoItems = rows.filter(x => !x.completed).slice(0, 5).map(x => ({ key: `a-${x.id}`, id: x.id, title: x.title, deadline: x.endTime, progress: `${x.acceptedCount || 0}/${x.problemCount || 0}`, kind: 'assignment', route: 'assignment' }));
        }
        const pushRows = pushes.data.data || [];
        pushRows.slice(0, 5 - this.todoItems.length).forEach(x => this.todoItems.push({ key: `p-${x.id}`, id: x.pid, title: x.title || x.problemId, deadline: x.deadline, kind: 'push', route: 'problem' }));
        this.loadRecommendations();
      }).finally(() => { this.todoLoading = false; });
    },
    loadRecommendations(refresh) {
      if (api.getRecommendedProblems) {
        api.getRecommendedProblems(refresh).then(res => {
          this.recommendations = (res.data.data || []).slice(0, 4);
        });
      } else {
        api.getProblemList({ limit: 4, currentPage: 1 }).then(res => {
          this.recommendations = (res.data.data.records || []).slice(0, 4);
        });
      }
    },
    openTodo(item) {
      if (item.route === 'assignment') this.$router.push({ name: 'AssignmentDetails', params: { assignmentID: item.id } });
      else if (item.route === 'admin-assignment') this.$router.push('/admin/assignment');
      else this.$router.push({ name: 'ProblemDetails', params: { problemID: item.problemId || item.id } });
    },
    goRecommendedProblem(item) { this.$router.push({ name: 'ProblemDetails', params: { problemID: item.problemId || item.id } }); },

    getRecentContests() {
      this.loading.recentContests = true;
      api.getRecentContests().then(
        (res) => {
          this.contests = res.data.data;
          this.loading.recentContests = false;
        },
        (err) => {
          this.loading.recentContests = false;
        }
      );
    },
    getRecentUpdatedProblemList() {
      this.loading.recentUpdatedProblemsLoading = true;
      api.getRecentUpdatedProblemList().then(
        (res) => {
          this.recentUpdatedProblems = res.data.data;
          this.loading.recentUpdatedProblemsLoading = false;
        },
        (err) => {
          this.loading.recentUpdatedProblemsLoading = false;
        }
      );
    },
    getRecent7ACRank() {
      this.loading.recent7ACRankLoading = true;
      api.getRecent7ACRank().then(
        (res) => {
          this.recentUserACRecord = res.data.data;
          this.loading.recent7ACRankLoading = false;
        },
        (err) => {
          this.loading.recent7ACRankLoading = false;
        }
      );
    },
    goContest(cid) {
      if (!this.isAuthenticated) {
        myMessage.warning(this.$i18n.t("m.Please_login_first"));
        this.$store.dispatch("changeModalStatus", { visible: true });
      } else {
        this.$router.push({
          name: "ContestDetails",
          params: { contestID: cid },
        });
      }
    },
    goContestList(type) {
      this.$router.push({
        name: "ContestList",
        query: {
          type,
        },
      });
    },
    goProblem(event) {
      this.$router.push({
        name: "ProblemDetails",
        params: {
          problemID: event.row.problemId,
        },
      });
    },
    goUserHome(username, uid) {
      this.$router.push({
        path: "/user-home",
        query: { uid, username },
      });
    },
    getDuration(startTime, endTime) {
      return time.formatSpecificDuration(startTime, endTime);
    },
    getRankTagClass(rowIndex) {
      return "rank-tag no" + (rowIndex + 1);
    },
  },
  computed: {
    ...mapState(["websiteConfig"]),
    ...mapGetters(["isAuthenticated", "userInfo", "isAdminRole"]),
    welcomeTitle() {
      if (this.isAuthenticated && this.userInfo && this.userInfo.username) {
        return this.$i18n.t('m.Welcome_User') + this.userInfo.username;
      }
      return this.$i18n.t('m.Welcome_to') + this.websiteConfig.shortName;
    },
  },
  watch: {
    isAuthenticated(value) { if (value) this.loadTodos(); else { this.todoItems = []; this.recommendations = []; } }
  },
};
</script>
<style>
.contest-card-running {
  border-color: rgb(25, 190, 107);
}
.contest-card-schedule {
  border-color: #f90;
}
</style>
<style scoped>
:deep(.el-card__header){
  padding: 0.6rem 1.25rem !important;
}
.card-top {
  margin-top: 20px;
}
.home-contest {
  text-align: left;
  font-size: 21px;
  font-weight: 500;
  line-height: 30px;
}
.el-carousel__item h3 {
  color: #475669;
  font-size: 14px;
  opacity: 0.75;
  line-height: 200px;
  margin: 0;
}

.contest-card {
  margin-bottom: 20px;
}
.contest-title {
  font-size: 1.15rem;
  font-weight: 600;
}
.contest-type-auth {
  text-align: center;
  margin-top: -10px;
  margin-bottom: 5px;
}
ul,
li {
  padding: 0;
  margin: 0;
  list-style: none;
}
.contest-info {
  text-align: center;
}
.contest-info li {
  display: inline-block;
  padding-right: 10px;
}

:deep(.contest-card-running .el-card__header){
  border-color: rgb(25, 190, 107);
  background-color: rgba(94, 185, 94, 0.15);
}
.contest-card-running .contest-title {
  color: #5eb95e;
}

:deep(.contest-card-schedule .el-card__header){
  border-color: #f90;
  background-color: rgba(243, 123, 29, 0.15);
}

.contest-card-schedule .contest-title {
  color: #f37b1d;
}

.content-center {
  text-align: center;
}
.clearfix:before,
.clearfix:after {
  display: table;
  content: "";
}
.clearfix:after {
  clear: both;
}
.welcome-title {
  font-weight: 600;
  font-size: 25px;
  font-family: "Raleway";
}
.contest-status {
  float: right;
}
.img-carousel {
  height: 490px;
}
.todo-panel { min-height: 440px; padding: 8px 4px; }
.todo-item { display:flex; align-items:center; justify-content:space-between; gap:10px; padding:14px 8px; border-bottom:1px solid var(--el-border-color-lighter); cursor:pointer; }
.todo-item:hover { background:var(--el-fill-color-light); }
.todo-main { display:flex; align-items:center; gap:8px; min-width:0; }
.todo-title { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.todo-meta { color:#909399; font-size:12px; white-space:nowrap; }
.todo-more { display:block; text-align:center; margin-top:15px; }
.todo-empty-title { text-align:center; padding:12px 0; color:#909399; }
.section-header { display:flex; align-items:center; justify-content:space-between; padding:10px 4px 12px; }
.section-tip { display:flex; align-items:center; gap:6px; color:var(--el-text-color-primary); font-weight:600; font-size:15px; }
.section-more { font-size:13px; color:#909399; }
.section-more:hover { color:var(--el-color-primary); }
.section-tip { display:flex; align-items:center; gap:6px; padding:10px 4px 14px; color:var(--el-text-color-primary); font-weight:600; font-size:15px; }
.todo-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:12px; padding:0 4px; }
.todo-card { display:flex; flex-direction:column; gap:8px; padding:14px 16px; background:#fff; border:1px solid var(--el-border-color-lighter); border-radius:10px; cursor:pointer; transition:all .15s ease; }
.todo-card:hover { border-color:var(--el-color-primary); box-shadow:0 4px 14px rgba(64,158,255,.15); transform:translateY(-1px); }
.todo-card-header { display:flex; align-items:center; justify-content:space-between; gap:8px; }
.todo-card-progress { font-size:12px; color:#909399; }
.todo-card-title { font-size:14px; font-weight:600; color:var(--el-text-color-primary); line-height:1.5; display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; }
.todo-card-deadline { font-size:12px; color:#e6a23c; margin-top:auto; }
.recommend-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:12px; padding:0 4px; }
.recommend-card { display:flex; flex-direction:column; gap:8px; min-height:100px; padding:14px 16px; background:#fff; border:1px solid var(--el-border-color-lighter); border-radius:10px; cursor:pointer; transition:all .15s ease; }
.recommend-card:hover { border-color:var(--el-color-primary); box-shadow:0 4px 14px rgba(64,158,255,.15); transform:translateY(-1px); }
.rc-id { font-size:12px; color:#909399; font-family:ui-monospace,Menlo,monospace; }
.rc-title { font-size:14px; font-weight:600; color:var(--el-text-color-primary); line-height:1.5; display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; }
.rc-meta { display:flex; align-items:center; justify-content:space-between; margin-top:auto; }
.rc-go { font-size:12px; color:var(--el-color-primary); }
.todo-none { text-align:center; color:#c0c4cc; padding:20px; }

@media screen and (max-width: 768px) {
  .contest-status {
    text-align: center;
    float: none;
    margin-top: 5px;
  }
  .contest-header {
    text-align: center;
  }
  .img-carousel {
    height: 220px;
    overflow: hidden;
  }
  .phone-margin {
    margin-top: 20px;
  }
}
.title .el-link {
  font-size: 21px;
  font-weight: 500;
  color: #444;
}
.clearfix h2 {
  color: #409eff;
}
.el-link.el-link--default:hover {
  color: #409eff;
  transition: all 0.28s ease;
}
.contest .content-info {
  padding: 0 70px 40px 70px;
}
.contest .contest-description {
  margin-top: 25px;
}
span.rank-tag.no1 {
  line-height: 24px;
  background: #bf2c24;
}

span.rank-tag.no2 {
  line-height: 24px;
  background: #e67225;
}

span.rank-tag.no3 {
  line-height: 24px;
  background: #e6bf25;
}

span.rank-tag {
  font: 16px/22px FZZCYSK;
  min-width: 14px;
  height: 22px;
  padding: 0 4px;
  text-align: center;
  color: #fff;
  background: #000;
  background: rgba(0, 0, 0, 0.6);
}
.user-avatar {
  margin-right: 5px !important;
  vertical-align: middle;
}
.cite {
  display: block;
  width: 14px;
  height: 0;
  margin: 0 auto;
  margin-top: -3px;
  border-right: 11px solid transparent;
  border-bottom: 0 none;
  border-left: 11px solid transparent;
}
.cite.no0 {
  border-top: 5px solid #bf2c24;
}
.cite.no1 {
  border-top: 5px solid #e67225;
}
.cite.no2 {
  border-top: 5px solid #e6bf25;
}

@media screen and (min-width: 1050px) {
  :deep(.vxe-table--body-wrapper){
    overflow-x: hidden !important;
  }
}
:deep(.el-image){
  height: 100%;
  width: 100%;
}
</style>
