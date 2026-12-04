<template>
  <el-row :gutter="18">
    <el-col :sm="24" :md="18" :lg="18">
      <el-card shadow="always" id="guide-problem-list">
        <template #header><div >
          <el-row :gutter="20" style="margin-bottom: 0.5em;">
            <el-col :xs="24" :sm="6">
              <span class="problem-list-title">{{ $t('m.Problem_List') }}</span>
            </el-col>
            <el-col :xs="24" :sm="6">
              <vxe-input
                v-model="query.keyword"
                :placeholder="$t('m.Enter_keyword')"
                type="search"
               
                @search-click="filterByKeyword"
                @keyup.enter="filterByKeyword"
                class="filter-mt"
              ></vxe-input>
            </el-col>
            <el-col
              :xs="12"
              :sm="6"
              style="text-align: center;"
              class="filter-mt"
            >
              <el-button
                type="primary"
                size="small"
                :icon="$icons.Refresh"
                round
                @click="onReset"
                >{{ $t('m.Reset') }}</el-button
              >
            </el-col>
          </el-row>

          <section>
            <b class="problem-filter">{{ $t('m.Problem_Bank') }}</b>
            <div>
              <el-tag
               
                class="filter-item"
                :effect="query.oj === 'All' ? 'dark' : 'plain'"
                @click="filterByOJ('All')"
                >{{ $t('m.All') }}</el-tag
              >
              <el-tag
               
                class="filter-item"
                :effect="
                  query.oj === 'Mine' || query.oj === '' ? 'dark' : 'plain'
                "
                @click="filterByOJ('Mine')"
                >{{ $t('m.My_OJ') }}</el-tag
              >
              <el-tag
               
                class="filter-item"
                v-for="(remoteOj, index) in REMOTE_OJ"
                :effect="query.oj == remoteOj.key ? 'dark' : 'plain'"
                :key="index"
                @click="filterByOJ(remoteOj.key)"
                >{{ remoteOj.name }}</el-tag
              >
            </div>
          </section>

          <section>
            <b class="problem-filter">{{ $t('m.Level') }}</b>
            <div>
              <el-tag
                class="filter-item"
                :effect="currentDifficultyTag ? 'plain' : 'dark'"
                @click="clearDifficulty"
                >{{ $t('m.All') }}</el-tag
              >
              <!-- 难度直接用「难度」分类下的 8 个标签：多标签是 AND，选两个必为空集，所以单选 -->
              <el-tag
                v-for="tag in difficultyTags"
                :key="tag.id"
                class="filter-item"
                :effect="isCurrentDifficulty(tag) ? 'dark' : 'plain'"
                :color="isCurrentDifficulty(tag) ? tag.color : ''"
                :style="difficultyTagStyle(tag)"
                @click="selectDifficulty(tag)"
                >{{ tag.name }}</el-tag
              >
            </div>
          </section>

          <!-- 标签维度：一级分类 → 二级标签多选（后端多标签为 AND，选多个需同时具备） -->
          <section class="tag-filter-row">
            <b class="problem-filter">{{ $t('m.Tags') }}</b>
            <div>
              <tag-filter-menu
                :groups="tagsAndClassificationList"
                :selected="filterTagList"
                :name-of="getTagClassificationName"
                :exclude-names="excludedTagGroups"
                @change="handleTagFilterChange"
                @clear="onReset"
              />
            </div>
          </section>

          <section>
            <b class="problem-filter">{{ $t('m.Source') }}</b>
            <div>
              <el-tag
                class="filter-item"
                :effect="currentSourceName ? 'plain' : 'dark'"
                @click="clearSource"
                >{{ $t('m.All') }}</el-tag
              >
              <!-- 来源行按 problem.source 文本匹配（标签名 = 来源值），单选：再点已选项即取消 -->
              <el-tag
                v-for="tag in sourceTags"
                :key="tag.id"
                class="filter-item"
                :effect="currentSourceName === tag.name ? 'dark' : 'plain'"
                :color="currentSourceName === tag.name ? tag.color : ''"
                :style="sourceTagStyle(tag)"
                @click="selectSource(tag)"
                >{{ tag.name }}</el-tag
              >
            </div>
          </section>

          <template
            v-if="(filterTagList.length > 0 || currentSourceName) && buildFilterTagList"
          >
            <el-row>
              <b class="problem-filter">{{ $t('m.Selected') }}</b>
              <el-tag
                :key="index"
                v-for="(tag, index) in filterTagList"
                closable
                :color="tag.color ? tag.color : '#409eff'"
                effect="dark"
                :disable-transitions="false"
                @close="removeTag(tag)"
               
                class="filter-item"
              >
                {{ tag.name }}
              </el-tag>
              <el-tag
                v-if="currentSourceName"
                class="filter-item"
                closable
                :color="currentSourceColor || '#409eff'"
                effect="dark"
                :disable-transitions="false"
                @close="clearSource"
                >{{ currentSourceName }}</el-tag
              >
            </el-row>
          </template>
        </div></template>
        <vxe-table
          border="inner"
          stripe
          ref="problemList"
          auto-resize
          :loading="loadings.table"
          @cell-mouseenter="cellHover"
          :data="problemList"
          :empty-text="emptyTableText"
        >
          <vxe-table-column title="" width="30" v-if="isAuthenticated">
            <template v-slot="{ row }">
              <template v-if="isGetStatusOk">
                <el-tooltip
                  :content="JUDGE_STATUS[row.myStatus]['name']"
                  placement="top"
                >
                  <template v-if="row.myStatus == 0">
                    <el-icon
                      
                      :style="getIconColor(row.myStatus)"
                    ><Check /></el-icon>
                  </template>

                  <template v-else-if="row.myStatus != -10">
                    <el-icon
                      
                      :style="getIconColor(row.myStatus)"
                    ><Minus /></el-icon>
                  </template>
                </el-tooltip>
              </template>
            </template>
          </vxe-table-column>
          <vxe-table-column
            field="problemId"
            :title="$t('m.Problem_ID')"
            width="150"
            show-overflow
          >
            <template #header>
              <span
                class="sort-pill"
                :class="{ active: sortField === 'id' }"
                @click="toggleSort('id')"
                >{{ $t('m.Problem_ID')
                }}<i v-if="sortField === 'id'" class="sort-arrow">{{
                  sortOrder === 'asc' ? '↑' : '↓'
                }}</i></span
              >
            </template>
          </vxe-table-column>

          <vxe-table-column
            field="title"
            :title="$t('m.Problem')"
            min-width="150"
            show-overflow
          >
            <template v-slot="{ row }">
              <a @click="getProblemUri(row.problemId)" class="title-a">{{
                row.title
              }}</a>
            </template>
          </vxe-table-column>

          <vxe-table-column :title="$t('m.Problem_Rating_Value')" min-width="100">
            <template #default="{ row }">
              {{ problemValues[row.pid]?.score ?? '—' }}
              <small v-if="problemValues[row.pid]?.provisional">{{ $t('m.Rating_Provisional') }}</small>
            </template>
          </vxe-table-column>

          <vxe-table-column field="source" min-width="140" show-overflow>
            <template #header>
              <span>{{ $t('m.Source') }}</span>
              <span
                class="tag-toggle-btn"
                :class="{ active: tagVisible }"
                @click="toggleTagVisible"
                >#</span
              >
            </template>
            <template #default="{ row }">
              {{ row.source }}
            </template>
          </vxe-table-column>

          <vxe-table-column
            field="tag"
            :title="$t('m.Tags')"
            min-width="230"
            visible="false"
          >
            <template v-slot="{ row }">
              <span
                class="el-tag el-tag--small"
                :style="
                  'cursor: pointer;margin-right:7px;color:#FFF;background-color:' +
                    (tag.color ? tag.color : '#409eff')
                "
                v-for="tag in problemTags(row)"
                :key="tag.id"
                @click="addTag(tag)"
                >{{ tag.name }}</span
              >
            </template>
          </vxe-table-column>
          <vxe-table-column
            field="total"
            :title="$t('m.Total')"
            min-width="80"
          ></vxe-table-column>
          <vxe-table-column
            field="ac"
            :title="$t('m.AC_Rate')"
            min-width="120"
            align="center"
          >
            <template #header>
              <span
                class="sort-pill"
                :class="{ active: sortField === 'ac' }"
                @click="toggleSort('ac')"
                >{{ $t('m.AC_Rate')
                }}<i v-if="sortField === 'ac'" class="sort-arrow">{{
                  sortOrder === 'asc' ? '↑' : '↓'
                }}</i></span
              >
            </template>
            <template v-slot="{ row }">
              <span>
                <el-tooltip
                  effect="dark"
                  :content="row.ac + '/' + row.total"
                  placement="top"
                  style="margin-top:0"
                >
                  <el-progress
                    :text-inside="true"
                    :stroke-width="20"
                    :color="customColors"
                    :percentage="getPassingRate(row.ac, row.total)"
                  ></el-progress>
                </el-tooltip>
              </span>
            </template>
          </vxe-table-column>
        </vxe-table>
      </el-card>
      <Pagination
        :total="total"
        :page-size="limit"
        @on-change="pushRouter"
        v-model:current="query.currentPage"
        @on-page-size-change="onPageSizeChange"
        :layout="'prev, pager, next, sizes'"
      ></Pagination>
    </el-col>

    <el-col :sm="24" :md="6" :lg="6">
      <el-card style="text-align:center">
        <span class="panel-title">{{ currentProblemTitle }}</span>
        <el-row v-for="(record, index) in problemRecord" :key="index">
          <el-col :xs="5" :sm="4" :md="6" :lg="4" style="margin-top: 10px;">
            <el-tag
              effect="dark"
              size="small"
              :color="JUDGE_STATUS[record.status].rgb"
              >{{ JUDGE_STATUS[record.status].short }}</el-tag
            >
          </el-col>
          <el-col :xs="19" :sm="20" :md="18" :lg="20">
            <el-progress
              :text-inside="true"
              :stroke-width="20"
              :percentage="record.count"
              :color="JUDGE_STATUS[record.status].rgb"
            ></el-progress>
          </el-col>
        </el-row>
      </el-card>
      <el-card :padding="10" style="margin-top:20px">
        <template #header><div  style="text-align: center;">
          <span class="taglist-title">{{ OJName + ' ' + $t('m.Tags') }}</span>
          <div style="margin: 10px 0;">
            <el-input
             
              :prefix-icon="$icons.Search"
              :placeholder="$t('m.Search_Filter_Tag')"
              v-model="searchTag"
              @keyup.enter="filterSearchTag"
              @input="filterSearchTag"
              clearable
            >
            </el-input>
          </div>
        </div></template>
        <template v-if="searchTagClassificationList.length > 0" v-loading="loadings.tag">
          <el-row :gutter="10" v-for="(item,index) in secondClassificationTemp" 
              :key="index">
            <el-col  v-for="(tagsAndClassification,i) in item" :key="i"
              :span="query.oj == 'All' || (secondClassificationTemp.length==index+1 && item.length == i+1 && i%2 ==0)
              ?24:12">
              <el-collapse v-model="activeTagClassificationIdList" style="margin-top:10px">
                  <el-collapse-item :title="getTagClassificationName(tagsAndClassification.classification)"
                    v-if="tagsAndClassification.classification != null 
                        || tagsAndClassification.tagList.length > 0 " 
                    :name="tagsAndClassification.classification == null?-1:tagsAndClassification.classification.id">
                    <el-button
                      v-for="tag in tagsAndClassification.tagList"
                      :key="tag.id"
                      @click="addTag(tag)"
                      type="ghost"
                      size="small"
                      class="tag-btn"
                      :disabled="!tag.problemCount && !isDifficultyTag(tag)"
                      :style="
                        tag.problemCount || isDifficultyTag(tag)
                          ? 'color:#FFF;background-color:' +
                            (tag.color ? tag.color : '#409eff')
                          : ''
                      "
                      >{{ tag.name
                      }}<span v-if="tag.problemCount" class="tag-btn-count">{{
                        tag.problemCount
                      }}</span></el-button
                    >
                  </el-collapse-item>
              </el-collapse>
            </el-col>
          </el-row>
          <el-button long id="pick-one" @click="pickone">
            <i class="fa fa-random"></i>
            {{ $t('m.Pick_a_random_question') }}
          </el-button>
        </template>
        <template v-else>
          <el-empty :description="$t('m.No_Data')"></el-empty>
        </template>
      </el-card>
    </el-col>
  </el-row>
</template>

<script>
import { mapGetters } from 'vuex';
import api from '@/common/api';
import {
  JUDGE_STATUS,
  JUDGE_STATUS_RESERVE,
  REMOTE_OJ,
} from '@/common/constants';
import utils from '@/common/utils';
import myMessage from '@/common/message';
import Pagination from '@/components/oj/common/Pagination';
import TagFilterMenu from '@/components/oj/common/TagFilterMenu';
export default {
  name: 'ProblemList',
  components: {
    Pagination,
    TagFilterMenu,
  },
  data() {
    return {
      JUDGE_STATUS: {},
      JUDGE_STATUS_RESERVE: {},
      REMOTE_OJ: {},
      tagsAndClassificationList:[],
      tagVisible: false,
      currentProblemTitle: '',
      problemRecord: [],
      problemList: [],
      problemValues: {},
      limit: 30,
      total: 100,
      isGetStatusOk: false,
      loadings: {
        table: true,
        tag: true,
      },
      filterConfig: { remote: true },
      filterTagList: [],
      buildFilterTagList: false,
      // 「难度」已提升为独立一行，标签菜单里不再重复展示该分类
      excludedTagGroups: ['难度', '来源'],
      routeName: '',
      query: {
        keyword: '',
        oj: '',
        tagId: '',
        // 来源：按 problem.source 文本精确匹配（不是标签）
        source: '',
        currentPage: 1,
        // 排序：id_asc | id_desc | ac_asc | ac_desc（始终有一种排序生效，默认按题目ID升序）
        sort: 'id_asc',
      },
      customColors: [
        { color: '#909399', percentage: 20 },
        { color: '#f56c6c', percentage: 40 },
        { color: '#e6a23c', percentage: 60 },
        { color: '#1989fa', percentage: 80 },
        { color: '#67c23a', percentage: 100 },
      ],
      searchTag: '',
      searchTagClassificationList: [],
      activeTagClassificationIdList:[],
      // 标签筛选的防抖句柄：连点多个标签时只发一次列表请求
      tagFilterTimer: null
    };
  },
  created() {
    this.init();
  },

  mounted() {
    this.JUDGE_STATUS_RESERVE = Object.assign({}, JUDGE_STATUS_RESERVE);
    this.JUDGE_STATUS = Object.assign({}, JUDGE_STATUS);
    this.REMOTE_OJ = Object.assign({}, REMOTE_OJ);
    this.currentProblemTitle = this.$i18n.t('m.Touch_Get_Status');
    // 初始化
    this.problemRecord = [
      { status: 0, count: 100 },
      { status: -1, count: 100 },
      { status: 1, count: 100 },
      { status: 2, count: 100 },
      { status: 3, count: 100 },
      { status: -3, count: 100 },
      { status: -2, count: 100 },
      { status: 4, count: 100 },
    ];
    this.getTagList(this.query.oj);
    this.loadings.table = true;
    setTimeout(() => {
      // 将指定列设置为隐藏状态
      this.$refs.problemList.getColumnByField('tag').visible = false;
      this.$refs.problemList.refreshColumn();
      this.loadings.table = false;
    }, 200);
    this.getData();
  },
  beforeUnmount() {
    clearTimeout(this.tagFilterTimer);
  },
  methods: {
    init() {
      this.routeName = this.$route.name;
      let query = this.$route.query;
      this.query.oj = query.oj || 'Mine';
      this.query.keyword = query.keyword || '';
      try {
        this.query.tagId = JSON.parse(query.tagId);
      } catch (error) {
        this.query.tagId = [];
      }
      this.query.currentPage = parseInt(query.currentPage) || 1;
      this.limit = parseInt(query.limit) || 30;
      this.query.sort = query.sort || 'id_asc';
      this.query.source = query.source || '';
      if (this.query.currentPage < 1) {
        this.query.currentPage = 1;
      }
    },

    getData() {
      this.getProblemList();
    },

    pushRouter() {
      this.query.tagId = JSON.stringify(
        this.filterTagList.map((tagJson) => tagJson.id)
      );
      this.query.limit = this.limit;
      this.$router.push({
        path: '/problem',
        query: this.query,
      });
    },
    onPageSizeChange(pageSize) {
      this.limit = pageSize;
      this.pushRouter();
    },
    getPercentage(partNumber, total) {
      return partNumber == 0
        ? 0
        : Math.round((partNumber / total) * 10000) / 100.0;
    },
    getPassingRate(ac, total) {
      if (!total) {
        return 0;
      }
      return ((ac / total) * 100).toFixed(2);
    },
    // 处理触碰或鼠标悬浮某题目，在右上方显示对应的提交数据
    cellHover(event) {
      let problem = event.data[event.rowIndex];
      let record;
      if (problem.type == 0) {
        // ACM类型题目
        record = [
          { status: 0, count: this.getPercentage(problem.ac, problem.total) },
          { status: -1, count: this.getPercentage(problem.wa, problem.total) },
          { status: 1, count: this.getPercentage(problem.tle, problem.total) },
          { status: 2, count: this.getPercentage(problem.mle, problem.total) },
          { status: 3, count: this.getPercentage(problem.re, problem.total) },
          { status: -3, count: this.getPercentage(problem.pe, problem.total) },
          { status: -2, count: this.getPercentage(problem.ce, problem.total) },
          { status: 4, count: this.getPercentage(problem.se, problem.total) },
        ];
      } else {
        // OI类型题目
        record = [
          { status: 0, count: this.getPercentage(problem.ac, problem.total) },
          { status: 8, count: this.getPercentage(problem.pa, problem.total) },
          { status: -1, count: this.getPercentage(problem.wa, problem.total) },
          { status: 1, count: this.getPercentage(problem.tle, problem.total) },
          { status: 2, count: this.getPercentage(problem.mle, problem.total) },
          { status: 3, count: this.getPercentage(problem.re, problem.total) },
          { status: -3, count: this.getPercentage(problem.pe, problem.total) },
          { status: -2, count: this.getPercentage(problem.ce, problem.total) },
          { status: 4, count: this.getPercentage(problem.se, problem.total) },
        ];
      }

      this.problemRecord = record;
      this.currentProblemTitle = problem.title;
    },
    getProblemList() {
      let queryParams = Object.assign({}, this.query);
      if (queryParams.oj == 'All') {
        queryParams.oj = '';
      } else if (!queryParams.oj) {
        queryParams.oj = 'Mine';
      }
      queryParams.tagId = queryParams.tagId + '';
      queryParams.limit = this.limit;
      this.loadings.table = true;
      api.getProblemList(queryParams).then(
        (res) => {
          this.total = res.data.data.total;
          this.problemList = res.data.data.records;
          const currentRecords = this.problemList;
          this.problemValues = {};
          if (currentRecords.length) api.getProblemValues(currentRecords.map(row => row.pid)).then(({ data }) => {
            if (this.problemList === currentRecords) this.problemValues = data.data;
          }).catch(() => {});
          if (this.isAuthenticated) {
            // 如果已登录，则需要查询对当前页面题目列表中各个题目的提交情况
            let pidList = [];
            for (let index = 0; index <this.problemList.length; index++) {
              pidList.push(this.problemList[index].pid);
            }
            if (pidList.length > 0) {
              // 必须当前页有显示题目才发送查询请求
              this.isGetStatusOk = false;
              let isContestProblemList = false; // 为了与比赛题目区分
              api
                .getUserProblemStatus(pidList, isContestProblemList)
                .then((res) => {
                  let result = res.data.data;
                  for (
                    let index = 0;
                    index <this.problemList.length;
                    index++
                  ) {
                    this.problemList[index]['myStatus'] =
                      result[this.problemList[index].pid].status;
                  }
                  this.isGetStatusOk = true;
                });
            }
          }
          this.loadings.table = false;
        },
        (res) => {
          this.loadings.table = false;
        }
      );
    },
    getTagList(oj) {
      if (oj == 'Mine') {
        oj = 'ME';
      }
      this.loadings.tag = true;
      api.getProblemTagsAndClassification(oj).then(
        (res) => {
          this.tagsAndClassificationList = res.data.data;
          // 右栏「标签」卡片不再展示「来源」分类：来源已独立成行，按 problem.source 文本筛选
          this.searchTagClassificationList = this.withoutSourceGroup(res.data.data);
          this.syncFilterTagList();
          this.buildFilterTagList = true;
          this.loadings.tag = false;
        },
        (res) => {
          this.loadings.tag = false;
        }
      );
    },
    /** query.tagId 可能是数组（init 解析后）或 JSON 字符串（push 前），统一成 id 数组。 */
    selectedTagIds() {
      let ids = this.query.tagId;
      if (typeof ids === 'string') {
        try {
          ids = JSON.parse(ids);
        } catch (e) {
          ids = [];
        }
      }
      return Array.isArray(ids) ? ids.map((id) => String(id)) : [];
    },
    /**
     * 按 query.tagId 从已加载的标签树还原"已选标签"。
     * 组件不再随 query 重建（见 App.vue 的 key），所以浏览器前进/后退、
     * 或从其他页面带 query 进来时，必须自己把 chip 状态同步回来。
     */
    syncFilterTagList() {
      const byId = new Map();
      for (const group of this.tagsAndClassificationList || []) {
        for (const tag of group.tagList || []) {
          byId.set(String(tag.id), tag);
        }
      }
      this.filterTagList = this.selectedTagIds()
        .map((id) => byId.get(id))
        .filter(Boolean);
    },
    filterSearchTag() {
      if (this.searchTag) {
        this.searchTagClassificationList = [];
        this.activeTagClassificationIdList = [];
        for(let tagsAndClassification of this.tagsAndClassificationList){
          if (tagsAndClassification.classification && tagsAndClassification.classification.name === '来源') continue;
          let tmpTagList = [];
          for(let tag of tagsAndClassification.tagList){
            if(tag.name.toLowerCase().indexOf(this.searchTag.toLowerCase()) >= 0){
              tmpTagList.push(tag);
            }
          }
          if(tmpTagList.length > 0){
            this.searchTagClassificationList.push(
              {
                classification: tagsAndClassification.classification,
                tagList:tmpTagList
              }
            )
            this.activeTagClassificationIdList.push(tagsAndClassification.classification == null? -1:tagsAndClassification.classification.id);
          }
        }
      } else {
        this.searchTagClassificationList = this.tagsAndClassificationList;
        this.activeTagClassificationIdList = [];
      }
    },
    toggleTagVisible() {
      this.tagVisible = !this.tagVisible;
      this.$refs.problemList.getColumnByField('tag').visible = this.tagVisible;
      this.$refs.problemList.refreshColumn();
    },
    onReset() {
      clearTimeout(this.tagFilterTimer);
      this.filterTagList = [];
      if (JSON.stringify(this.$route.query) != '{}') {
        this.$router.push({ name: 'ProblemList' });
      }
    },
    removeTag(tag) {
      this.filterTagList.splice(this.filterTagList.indexOf(tag), 1);
      this.applyTagFilterDebounced();
    },
    addTag(tag) {
      // 「来源」标签不再参与标签筛选（改由来源行按 problem.source 文本匹配）
      if (tag.tcid === 1) return;
      // 0 题的标签不可选（右栏按钮已禁用，这里再兜一层）；难度标签例外，为将来预留档位
      if (!tag.problemCount && !this.isDifficultyTag(tag)) return;
      let len = this.filterTagList.length;
      for (let i = 0; i <len; i++) {
        if (this.filterTagList[i].id == tag.id) {
          return;
        }
      }
      this.filterTagList.push(tag);
      this.applyTagFilterDebounced();
    },
    /**
     * 排序二选一：题目ID / AC 通过率，始终有一个生效（不会出现"未排序"）。
     * - 点当前列：升序 ↔ 降序切换
     * - 点另一列：题目ID 默认升序、AC 通过率默认降序（看高通过率更有意义）
     */
    toggleSort(field) {
      const current = this.query.sort || 'id_asc';
      const [activeField, order] = current.split('_');
      let next;
      if (field !== activeField) {
        next = field === 'ac' ? 'ac_desc' : 'id_asc';
      } else {
        next = order === 'asc' ? field + '_desc' : field + '_asc';
      }
      this.query.sort = next;
      this.query.currentPage = 1;
      this.pushRouter();
    },
    /** 去掉「来源」分类后的标签树（右栏卡片用；来源行要读完整树，所以不能直接改源数据） */
    withoutSourceGroup(groups) {
      return (groups || []).filter(
        (g) => !(g.classification && g.classification.name === '来源')
      );
    },
    /** 题目行内展示的标签：不重复展示「来源」标签（来源列已经是文本） */
    problemTags(row) {
      return (row.tags || []).filter((t) => t.tcid !== 1);
    },
    /** 是否属于「难度」分类：该分组不参与 0 题置灰（将来会有题） */
    isDifficultyTag(tag) {
      return this.difficultyTags.some((d) => String(d.id) === String(tag.id));
    },
    isCurrentDifficulty(tag) {
      return (
        !!this.currentDifficultyTag &&
        String(this.currentDifficultyTag.id) === String(tag.id)
      );
    },
    /** 未选中时按标签自身颜色染色，选中时实心（与标签菜单风格一致） */
    difficultyTagStyle(tag) {
      if (this.isCurrentDifficulty(tag)) return 'color:#fff';
      return tag.color ? `color:${tag.color};border-color:${tag.color}` : '';
    },
    /** 难度单选：再点已选中的一档就等于取消，回到「全部」 */
    selectDifficulty(tag) {
      const rest = this.filterTagList.filter((t) => !this.isDifficultyTag(t));
      this.filterTagList = this.isCurrentDifficulty(tag) ? rest : [...rest, tag];
      this.applyTagFilterDebounced();
    },
    clearDifficulty() {
      const rest = this.filterTagList.filter((t) => !this.isDifficultyTag(t));
      if (rest.length === this.filterTagList.length) return;
      this.filterTagList = rest;
      this.applyTagFilterDebounced();
    },
    /** 未选中时按标签自身颜色染色，选中时实心 */
    sourceTagStyle(tag) {
      if (this.currentSourceName === tag.name) return 'color:#fff';
      return tag.color ? `color:${tag.color};border-color:${tag.color}` : '';
    },
    /** 来源单选：按 problem.source 文本匹配，再点已选中的一项等于取消 */
    selectSource(tag) {
      this.query.source = this.query.source === tag.name ? '' : tag.name;
      this.query.currentPage = 1;
      this.pushRouter();
    },
    clearSource() {
      if (!this.query.source) return;
      this.query.source = '';
      this.query.currentPage = 1;
      this.pushRouter();
    },
    /** 新「标签」筛选行的回调：面板可连续多选，这里合并成一次查询。 */
    handleTagFilterChange(tags) {
      this.filterTagList = tags;
      this.applyTagFilterDebounced();
    },
    applyTagFilterDebounced() {
      clearTimeout(this.tagFilterTimer);
      this.tagFilterTimer = setTimeout(() => {
        this.tagFilterTimer = null;
        this.filterByTag();
      }, 300);
    },
    filterByTag() {
      this.query.currentPage = 1;
      this.pushRouter();
    },
    filterByOJ(oj) {
      this.query.oj = oj;
      if (oj != 'All') {
        this.filterTagList = [];
        this.query.source = '';
      }
      this.query.currentPage = 1;
      this.getTagList(this.query.oj);
      this.pushRouter();
    },
    filterByKeyword() {
      this.query.currentPage = 1;
      this.pushRouter();
    },
    pickone() {
      api.pickone().then((res) => {
        myMessage.success(this.$i18n.t('m.Good_luck_to_you'));
        this.$router.push({
          name: 'ProblemDetails',
          params: { problemID: res.data.data.problemId },
        });
      });
    },
    getProblemUri(problemId) {
      this.$router.push({
        name: 'ProblemDetails',
        params: {
          problemID: problemId,
        },
      });
    },
    getLevelColor(difficulty) {
      return utils.getLevelColor(difficulty);
    },
    getLevelName(difficulty) {
      return utils.getLevelName(difficulty);
    },
    getIconColor(status) {
      return (
        'font-weight: 600;font-size: 16px;color:' +
        this.JUDGE_STATUS[status].rgb
      );
    },
    getTagClassificationName(classification){
      if(classification !=null){
        let name = '';
        let oj = this.query.oj;
        if(oj == 'All'){
          switch(classification.oj){
            case "ME":
              name = '['+this.$i18n.t('m.My_OJ')+'] '
              break;
            case "AC":
              name = '[AtCoder] ';
              break;
            case "CF":
              name = '[Codeforces] ';
              break;
            default:
              name = '['+classification.oj+'] '
          }
        }
        return name + classification.name;
      }else{
        return this.$i18n.t('m.Unclassified');
      }
    }
  },
  computed: {
    ...mapGetters(['isAuthenticated']),
    sortField() {
      return ((this.query.sort || '').split('_')[0]) || '';
    },
    sortOrder() {
      return ((this.query.sort || '').split('_')[1]) || '';
    },
    // 「难度」分类下的 8 个标签
    difficultyTags() {
      const group = (this.tagsAndClassificationList || []).find(
        (g) => g.classification && g.classification.name === '难度'
      );
      return group ? group.tagList || [] : [];
    },
    currentDifficultyTag() {
      return (
        this.filterTagList.find((t) =>
          this.difficultyTags.some((d) => String(d.id) === String(t.id))
        ) || null
      );
    },
    // 「来源」分类下的标签（一本通在线评测 / 赵老师原创 / 学生投稿 …）
    sourceTags() {
      const group = (this.tagsAndClassificationList || []).find(
        (g) => g.classification && g.classification.name === '来源'
      );
      return group ? group.tagList || [] : [];
    },
    currentSourceName() {
      return this.query.source || '';
    },
    // 已选来源 chip 用对应标签的颜色（没有同名标签时用默认色）
    currentSourceColor() {
      const hit = this.sourceTags.find((t) => t.name === this.currentSourceName);
      return hit ? hit.color : '';
    },
    // 列表为空时给出可读原因：标签是 AND 语义，选多了很容易交集为空
    emptyTableText() {
      const n = this.filterTagList.length + (this.currentSourceName ? 1 : 0);
      if (n > 1) return this.$t('m.No_Problem_All_Tags');
      if (n === 1) return this.$t('m.No_Problem_For_Tag');
      return this.$t('m.No_Data');
    },
    OJName() {
      if (this.query.oj == 'Mine' || !this.$route.query.oj) {
        return this.$i18n.t('m.My_OJ');
      } else if (this.query.oj == 'All') {
        return this.$i18n.t('m.All');
      } else {
        return this.query.oj;
      }
    },
    secondClassificationTemp(){
      let index = 0;
      let count = 2;		//两个一组
      let arrTemp = [];
      let tagsClassificationList = this.searchTagClassificationList;
      let len = tagsClassificationList.length;
      for(let i=0;i<len;i++){
        index = parseInt(i/count);
        if (arrTemp.length <= index) {
          arrTemp.push([]);
        }
        arrTemp[index].push(tagsClassificationList[i])
      }
      return arrTemp
    }
  },
  watch: {
    $route(newVal, oldVal) {
      if (newVal === oldVal) return;
      const prevOj = this.query.oj;
      this.init();
      // 组件不再因 query 变化而重建，筛选状态需要在这里同步回 UI：
      // oj 变了要重拉标签树（标签集合随 oj 不同），否则只需按 tagId 还原 chip。
      if (prevOj !== this.query.oj) {
        this.getTagList(this.query.oj);
      } else {
        this.syncFilterTagList();
      }
      this.getData();
    },
    isAuthenticated(newVal) {
      if (newVal === true) {
        this.init();
        this.getData();
      }
    },
  },
};
</script>

<style scoped>
.problem-list-title {
  font-size: 2em;
  font-weight: 500;
  line-height: 30px;
}

.taglist-title {
  font-size: 21px;
  font-weight: 500;
}

section {
  display: flex;
  align-items: flex-start;
  margin-bottom: 0.8em;
}
.problem-filter {
  flex: none;
  margin-right: 1em;
  /* 与 .filter-item 用同一个 margin-top，且做成和 el-tag 一样的 24px 盒子、文本居中：
     这样标签名和第一行标签值必然水平居中。原来用 align-items: baseline 配合
     8px vs 0.5em 的不等 margin、16px vs 13px 的字号，浏览器解析出来的基线是错开的。 */
  margin-top: 6px;
  height: 24px;
  line-height: 24px;
  font-weight: bolder;
  white-space: nowrap;
  font-size: 16px;
}
.filter-item,
/* 标签行由子组件渲染，父组件的 scoped 选择器只能到子组件根节点，
   这里用 :deep() 让行内尺寸规则同样命中部件的 el-tag */
.tag-filter-row :deep(.filter-item) {
  margin-right: 1em;
  margin-top: 6px;
  font-size: 13px;
}
.filter-item:hover,
.tag-filter-row :deep(.filter-item:hover) {
  cursor: pointer;
}

@media only screen and (max-width: 767px) {
  .filter-mt {
    margin-top: 8px;
  }
}

:deep(.el-tag--dark){
  border-color: #d9ecff;
}
:deep(.tag-btn){
  margin-left: 4px !important;
  margin-top: 4px;
}
/* 排序表头：空心=未选，实心=已选 */
.sort-pill {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 0 8px;
  border-radius: 10px;
  border: 1px solid var(--el-color-primary);
  color: var(--el-color-primary);
  background: transparent;
  cursor: pointer;
  user-select: none;
  font-size: 13px;
  line-height: 20px;
  transition: background-color 0.15s, color 0.15s;
}
.sort-pill:hover {
  background: var(--el-color-primary-light-9);
}
.sort-pill.active {
  background: var(--el-color-primary);
  color: #fff;
}
.sort-arrow {
  font-style: normal;
  font-size: 12px;
}
:deep(.tag-btn-count){
  margin-left: 4px;
  font-size: 11px;
  opacity: 0.75;
}
:deep(.vxe-checkbox .vxe-checkbox--label){
  overflow: unset !important;
}
:deep(.vxe-input){
  width: 100%;
}
#pick-one {
  margin-top: 10px;
}
:deep(.el-card__header){
  border-bottom: 0px;
  padding-bottom: 0px;
}
@media screen and (min-width: 1200px) {
  :deep(.el-card__body){
    padding-top: 0px;
    margin-top: 5px;
  }
}
ul {
  float: right;
}
.title-a {
  color: #495060;
  font-family: inherit;
  font-size: 14px;
  font-weight: 500;
}
.el-progress {
  margin-top: 15px;
}

@media screen and (min-width: 1050px) {
  :deep(.vxe-table--body-wrapper){
    overflow-x: hidden !important;
  }
}

:deep(.el-collapse-item__header){
  font-weight: bolder !important;
  height: 38px !important;
  line-height: 38px !important;
  font-size: 15px !important;
}
:deep(.el-collapse-item__content){
  padding-bottom: 10px !important;
}
.tag-toggle-btn {
  cursor: pointer;
  margin-left: 6px;
  font-weight: bold;
  color: #909399;
  user-select: none;
}
.tag-toggle-btn.active {
  color: #409eff;
}
</style>
