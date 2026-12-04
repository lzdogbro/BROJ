<template>
  <div>
    <el-card shadow="always" class="training-header">
      <template #header><div >
        <span class="panel-title">{{ training.title }}</span>
      </div></template>
      <template v-if="isAuthenticated">
        <div>
          <el-tooltip
            effect="dark"
            :content="training.acCount + '/' + training.problemCount"
            placement="top"
          >
            <el-progress
              :text-inside="true"
              :stroke-width="20"
              :percentage="getAcProblemPercent()"
              :color="customColors"
            ></el-progress>
          </el-tooltip>
        </div>
        <div class="count">
          {{ training.acCount + ' / ' + training.problemCount }}
        </div>
      </template>
    </el-card>
    <div class="card-top">
      <el-tabs v-model="activeTab">
        <el-tab-pane name="detail">
          <template #label><span 
            ><el-icon ><HomeFilled /></el-icon>&nbsp;{{
              $t('m.Training_Introduction')
            }}</span
          ></template>
          <el-row :gutter="30">
            <el-col :sm="24" :md="7">
              <el-card
                v-if="trainingPasswordFormVisible"
                class="password-form-card"
              >
                <template #header><div >
                  <span class="panel-title" style="color: #e6a23c;"
                    ><el-icon ><WarningFilled /></el-icon>
                      {{ $t('m.Password_Required') }}
                    </span
                  >
                </div></template>
                <h3>
                  {{ $t('m.To_Enter_Training_Need_Password') }}
                </h3>
                <el-form>
                  <el-input
                    v-model="trainingPassword"
                    type="password"
                    :placeholder="$t('m.Enter_the_training_password')"
                    @keydown.enter="checkPassword"
                    style="width:70%"
                  />
                  <el-button
                    type="primary"
                    @click="checkPassword"
                    :loading="btnLoading"
                    style="margin:5px"
                    >{{ $t('m.OK') }}</el-button
                  >
                </el-form>
              </el-card>
              <el-card>
                <div class="info-rows">
                  <div>
                    <span>
                      <span>{{ $t('m.Training_Number') }}</span>
                    </span>
                    <span>
                      <span>{{ training.rank }}</span>
                    </span>
                  </div>
                  <div>
                    <span>
                      <span>{{ $t('m.Training_Auth') }}</span>
                    </span>
                    <span v-if="training.auth">
                      <el-tag
                        :type="TRAINING_TYPE[training.auth]['color']"
                        effect="dark"
                      >
                        {{ $t('m.Training_' + training.auth) }}
                      </el-tag>
                    </span>
                  </div>
                  <div>
                    <span>
                      <span>{{ $t('m.Training_Category') }}</span>
                    </span>
                    <span>
                      <span
                        ><el-tag
                         
                          class="category-item"
                          :style="
                            'color: #fff;background-color: ' +
                              training.categoryName +
                              ';background-color: ' +
                              training.categoryColor
                          "
                          >{{ training.categoryName }}</el-tag
                        ></span
                      >
                    </span>
                  </div>

                  <div>
                    <span>
                      <span>{{ $t('m.Training_Total_Problems') }}</span>
                    </span>
                    <span>
                      <span>{{ training.problemCount }}</span>
                    </span>
                  </div>
                  <div>
                    <span>
                      <span>{{ $t('m.Author') }}</span>
                    </span>
                    <span>
                      <span
                        ><el-link
                          type="info"
                          @click="goUserHome(training.author)"
                          >{{ training.author }}</el-link
                        ></span
                      >
                    </span>
                  </div>
                  <div>
                    <span>
                      <span>{{ $t('m.Recent_Update') }}</span>
                    </span>
                    <span>
                      <span>{{ $localtime(training.gmtModified) }}</span>
                    </span>
                  </div>
                </div>
              </el-card>
            </el-col>
            <el-col :sm="24" :md="17">
              <el-card>
                <template #header><div >
                  <span class="panel-title">{{
                    $t('m.Training_Introduction')
                  }}</span>
                </div></template>
                <Markdown 
                  :isAvoidXss="groupID" 
                  :content="training.description">
                </Markdown>
              </el-card>
            </el-col>
          </el-row>
        </el-tab-pane>

        <el-tab-pane
          name="problems"
          :disabled="trainingMenuDisabled"
        >
          <template #label><span 
            ><i class="fa fa-list" aria-hidden="true"></i>&nbsp;{{
              $t('m.Problem_List')
            }}</span
          ></template>
          <transition name="el-zoom-in-bottom">
            <router-view v-if="isProblemDetail"></router-view>
          </transition>
          <keep-alive>
            <TrainingProblemList
              v-if="activeTab === 'problems' && !isProblemDetail"
            ></TrainingProblemList>
          </keep-alive>
        </el-tab-pane>


        <el-tab-pane
          name="rank"
          :disabled="trainingMenuDisabled"
          v-if="isPrivateTraining"
        >
          <template #label><span 
            ><i class="fa fa-bar-chart" aria-hidden="true"></i>&nbsp;{{
              $t('m.Record_List')
            }}</span
          ></template>
          <transition name="el-zoom-in-bottom">
            <keep-alive>
              <TrainingRank v-if="activeTab === 'rank'"></TrainingRank>
            </keep-alive>
          </transition>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script>
import { TRAINING_TYPE } from '@/common/constants';
import { mapState, mapGetters, mapActions } from 'vuex';
import myMessage from '@/common/message';
import api from '@/common/api';
import Markdown from '@/components/oj/common/Markdown';
import TrainingProblemList from '@/views/oj/training/TrainingProblemList';
import TrainingRank from '@/views/oj/training/TrainingRank';
export default {
  components: { 
    Markdown,
    TrainingProblemList,
    TrainingRank,
  },
  data() {
    return {
      route_name: 'TrainingDetails',
      activeTab: 'detail',
      TRAINING_TYPE: {},
      trainingPassword: '',
      btnLoading: false,
      customColors: [
        { color: '#909399', percentage: 20 },
        { color: '#f56c6c', percentage: 40 },
        { color: '#e6a23c', percentage: 60 },
        { color: '#1989fa', percentage: 80 },
        { color: '#67c23a', percentage: 100 },
      ],
      groupID:null,
    };
  },
  created() {
    this.route_name = this.$route.name;
    this.activeTab = this.tabFromRoute(this.route_name);
    let gid = this.$route.params.groupID;
    if(gid){
      this.groupID = gid;
      if (this.route_name == 'GroupTrainingProblemDetails') {
        this.route_name = 'GroupTrainingProblemList';
      }
    }else{
      if (this.route_name == 'TrainingProblemDetails') {
        this.route_name = 'TrainingProblemList';
      }
    }
    this.TRAINING_TYPE = Object.assign({}, TRAINING_TYPE);
    this.$store.dispatch('getTraining').then((res) => {
      this.changeDomTitle({ title: res.data.data.title });
    });
  },
  methods: {
    ...mapActions(['changeDomTitle']),
    tabFromRoute(name) {
      if (name === 'TrainingProblemList' || name === 'TrainingProblemDetails'
          || name === 'GroupTrainingProblemList' || name === 'GroupTrainingProblemDetails') {
        return 'problems';
      }
      if (name === 'TrainingRank' || name === 'GroupTrainingRank') {
        return 'rank';
      }
      return 'detail';
    },
    checkPassword() {
      if (this.trainingPassword === '') {
        myMessage.warning(this.$i18n.t('m.Enter_the_training_password'));
        return;
      }
      this.btnLoading = true;
      api.registerTraining(this.training.id + '', this.trainingPassword).then(
        (res) => {
          myMessage.success(this.$i18n.t('m.Register_training_successfully'));
          this.$store.commit('trainingIntoAccess', { intoAccess: true });
          this.btnLoading = false;
        },
        (res) => {
          this.btnLoading = false;
        }
      );
    },
    goUserHome(username) {
      this.$router.push({
        name: 'UserHome',
        query: { username: username },
      });
    },
    getAcProblemPercent() {
      if (!this.training.problemCount) {
        return 100;
      }
      if (this.training.acCount == null) {
        this.training.acCount = 0;
      }
      return (
        (this.training.acCount / this.training.problemCount) *
        100
      ).toFixed(2);
    },
  },
  computed: {
    ...mapState({
      training: (state) => state.training.training,
    }),
    ...mapGetters([
      'trainingPasswordFormVisible',
      'trainingMenuDisabled',
      'isPrivateTraining',
      'isAuthenticated',
    ]),
    isProblemDetail() {
      const name = this.$route.name;
      return name === 'TrainingProblemDetails' || name === 'GroupTrainingProblemDetails';
    },
  },
  watch: {
    $route(newVal) {
      this.route_name = newVal.name;
      this.activeTab = this.tabFromRoute(newVal.name);
      if(this.groupID){
         if (newVal.name == 'GroupTrainingProblemDetails') {
          this.route_name = 'GroupTrainingProblemList';
        }
      }else{
        if (newVal.name == 'TrainingProblemDetails') {
          this.route_name = 'TrainingProblemList';
        }
      }
      this.changeDomTitle({ title: this.training.title });
    },
  },
  beforeUnmount() {
    this.$store.commit('clearTraining');
  },
};
</script>

<style scoped>
.card-top {
  margin-top: 15px;
}
.training-header {
  text-align: center;
}
.count {
  margin-top: 10px;
  font-size: 18px;
  font-weight: 700;
}
.password-form-card {
  text-align: center;
  margin-bottom: 15px;
}

.info-rows > * {
  margin-bottom: var(--info-row-margin-bottom, 1em);
  display: flex;
  align-items: center;
  font-size: 16px;
  line-height: 1.5;
  color: rgba(0, 0, 0, 0.75);
}
.info-rows > * > *:first-child {
  flex: 1 0 auto;
  text-align: left;
}
.info-rows > :last-child {
  margin-bottom: 0;
}
:deep(.el-card__header){
  border-bottom: 0px;
  padding-bottom: 0px;
}
:deep(.el-tabs__nav-wrap){
  background: #fff;
  border-radius: 3px;
}
:deep(.el-tabs--top .el-tabs__item.is-top:nth-child(2)){
  padding-left: 20px;
}
</style>
