<template>
  <div class="admin-container">
    <div v-if="!mobileNar">
      <el-menu
        class="vertical_menu"
        :router="true"
        :default-active="currentPath"
      >
        <el-tooltip
            :content="$t('m.Click_To_Change_Web_Language')"
            placement="bottom"
            effect="dark"
          >
          <div class="logo" @click="changeWebLanguage(webLanguage == 'zh-CN' ? 'en-US' : 'zh-CN')">
            <img :src="imgUrl" alt="Online Judge Admin" />
          </div>
        </el-tooltip>
        <el-menu-item index="/admin/">
          <i class="fa fa-tachometer fa-size" aria-hidden="true"></i
          >{{ $t('m.Dashboard') }}
        </el-menu-item>
        <!-- <el-sub-menu v-if="isSuperAdmin" index="general"> -->
        <el-sub-menu index="general" v-if="isSuperAdmin">
          <template #title
            ><el-icon ><Menu /></el-icon>{{ $t('m.General') }}</template
          >
          <el-menu-item index="/admin/user">{{
            $t('m.User_Admin')
          }}</el-menu-item>
          <el-menu-item index="/admin/announcement">{{
            $t('m.Announcement_Admin')
          }}</el-menu-item>
          <el-menu-item index="/admin/notice">{{
            $t('m.SysNotice')
          }}</el-menu-item>
          <el-menu-item index="/admin/conf">{{
            $t('m.System_Config')
          }}</el-menu-item>
          <el-menu-item index="/admin/switch">{{
            $t('m.System_Switch')
          }}</el-menu-item>
        </el-sub-menu>
        <!-- <el-sub-menu index="problem" v-if="hasProblemPermission"> -->
        <el-sub-menu index="problem">
          <template #title
            ><i class="fa fa-bars fa-size" aria-hidden="true"></i
            >{{ $t('m.Problem_Admin') }}</template
          >
          <el-menu-item index="/admin/problems">{{
            $t('m.Problem_List')
          }}</el-menu-item>
          <el-menu-item index="/admin/problem/create">{{
            $t('m.Create_Problem')
          }}</el-menu-item>
          <el-menu-item index="/admin/problem/tag">{{
            $t('m.Admin_Tag')
          }}</el-menu-item>
           <el-menu-item index="/admin/group-problem/apply"
           v-if="isSuperAdmin || isProblemAdmin"
           >{{$t('m.Admin_Group_Apply_Problem')}}
           </el-menu-item>
          <el-menu-item
            index="/admin/problem/batch-operation"
            v-if="isSuperAdmin || isProblemAdmin"
            >{{ $t('m.Export_Import_Problem') }}</el-menu-item
          >
        </el-sub-menu>

        <el-sub-menu index="training">
          <template #title
            ><el-icon
              
              aria-hidden="true"
              style="font-size: 20px;"
            ><DocumentChecked /></el-icon>
            {{ $t('m.Training_Admin') }}</template
          >
          <el-menu-item index="/admin/training">{{
            $t('m.Training_List')
          }}</el-menu-item>
          <el-menu-item index="/admin/training/create">{{
            $t('m.Create_Training')
          }}</el-menu-item>
          <el-menu-item index="/admin/training/category">{{
            $t('m.Admin_Category')
          }}</el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="contest">
          <template #title
            ><i class="fa fa-trophy fa-size" aria-hidden="true"></i
            >{{ $t('m.Contest_Admin') }}</template
          >
          <el-menu-item index="/admin/contest">{{
            $t('m.Contest_List')
          }}</el-menu-item>
          <el-menu-item index="/admin/contest/create">{{
            $t('m.Create_Contest')
          }}</el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="assignment">
          <template #title
            ><el-icon
              aria-hidden="true"
              style="font-size: 20px;"
            ><List /></el-icon>
            {{ $t('m.Assignment_Admin') }}</template
          >
          <el-menu-item index="/admin/assignment">{{
            $t('m.Assignment_List')
          }}</el-menu-item>
          <el-menu-item index="/admin/assignment/create">{{
            $t('m.Create_Assignment')
          }}</el-menu-item>
          <el-menu-item index="/admin/assignment/group">{{
            $t('m.Student_Group_Admin')
          }}</el-menu-item>
        </el-sub-menu>

        <el-sub-menu index="discussion">
          <template #title
            ><i class="fa fa-comments fa-size" aria-hidden="true"></i
            >{{ $t('m.Discussion') }}</template
          >
          <el-menu-item index="/admin/discussion">{{
            $t('m.Discussion_Admin')
          }}</el-menu-item>
        </el-sub-menu>
      </el-menu>
      <div id="header">
        <el-row>
          <el-col :span="18">
            <div class="breadcrumb-container">
              <el-breadcrumb separator-class="el-icon-arrow-right">
                <el-breadcrumb-item :to="{ path: '/admin/' }">{{
                  $t('m.Home_Page')
                }}</el-breadcrumb-item>
                <el-breadcrumb-item v-for="item in routeList" :key="item.path">
                  {{ $t('m.' + item.meta.title.replaceAll(' ', '_')) }}
                </el-breadcrumb-item>
              </el-breadcrumb>
            </div>
          </el-col>
          <el-col :span="6" v-show="isAuthenticated">
            <i
              class="fa fa-font katex-editor fa-size"
              @click="katexVisible = true"
            ></i>
            <avatar
              :username="userInfo.username"
              :inline="true"
              :size="30"
              color="#FFF"
              :src="userInfo.avatar"
              :gender="userInfo.gender"
              class="drop-avatar"
            ></avatar>
            <el-dropdown
              @command="handleCommand"
              style="vertical-align: middle;"
            >
              <span
                >{{ userInfo.username
                }}<el-icon ><CaretBottom /></el-icon>
              </span>
              <template #dropdown><el-dropdown-menu >
                <el-dropdown-item command="logout">{{
                  $t('m.Logout')
                }}</el-dropdown-item>
              </el-dropdown-menu></template>
            </el-dropdown>
          </el-col>
        </el-row>
      </div>
    </div>

    <div v-else>
      <!-- 移动端固定顶栏 -->
      <div class="mobile-nav">
        <div class="mobile-nav-bar">
          <el-button
            text
            class="mobile-menu-btn"
            aria-label="menu"
            @click="opendrawer = true"
          >
            <el-icon><Expand /></el-icon>
          </el-button>

          <span class="mobile-title">
            {{ websiteConfig.shortName ? websiteConfig.shortName + ' ADMIN' : 'ADMIN' }}
          </span>

          <div class="mobile-nav-actions">
            <template v-if="isAuthenticated">
              <el-button text class="mobile-icon-btn" @click="katexVisible = true">
                <i class="fa fa-font katex-editor"></i>
              </el-button>

              <el-dropdown @command="handleCommand" placement="bottom-end">
                <span class="mobile-avatar-btn">
                  {{ userInfo.username }}<el-icon><CaretBottom /></el-icon>
                </span>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="logout">{{ $t('m.Logout') }}</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </div>
        </div>
      </div>
      <!-- 占位，避免内容被固定顶栏遮挡 -->
      <div class="mobile-nav-placeholder"></div>

      <!-- 侧边抽屉导航 -->
      <el-drawer
        v-model="opendrawer"
        direction="ltr"
        size="260px"
        :with-header="false"
        class="mobile-drawer"
      >
        <el-menu
          :router="true"
          :default-active="currentPath"
          @select="opendrawer = false"
        >
          <el-menu-item index="/admin/">
            <i class="fa fa-tachometer fa-size" aria-hidden="true"></i
            >{{ $t('m.Dashboard') }}
          </el-menu-item>
          <el-sub-menu index="general" v-if="isSuperAdmin">
            <template #title
              ><el-icon><Menu /></el-icon>{{ $t('m.General') }}</template
            >
            <el-menu-item index="/admin/user">{{
              $t('m.User_Admin')
            }}</el-menu-item>
            <el-menu-item index="/admin/announcement">{{
              $t('m.Announcement_Admin')
            }}</el-menu-item>
            <el-menu-item index="/admin/notice">{{
              $t('m.SysNotice')
            }}</el-menu-item>
            <el-menu-item index="/admin/conf">{{
              $t('m.System_Config')
            }}</el-menu-item>
            <el-menu-item index="/admin/switch">{{
              $t('m.System_Switch')
            }}</el-menu-item>
          </el-sub-menu>
          <el-sub-menu index="problem">
            <template #title
              ><i class="fa fa-bars fa-size" aria-hidden="true"></i
              >{{ $t('m.Problem_Admin') }}</template
            >
            <el-menu-item index="/admin/problems">{{
              $t('m.Problem_List')
            }}</el-menu-item>
            <el-menu-item index="/admin/problem/create">{{
              $t('m.Create_Problem')
            }}</el-menu-item>
            <el-menu-item index="/admin/problem/tag">{{
              $t('m.Admin_Tag')
            }}</el-menu-item>
            <el-menu-item
              index="/admin/group-problem/apply"
              v-if="isSuperAdmin || isProblemAdmin"
              >{{ $t('m.Admin_Group_Apply_Problem') }}</el-menu-item
            >
            <el-menu-item
              index="/admin/problem/batch-operation"
              v-if="isSuperAdmin || isProblemAdmin"
              >{{ $t('m.Export_Import_Problem') }}</el-menu-item
            >
          </el-sub-menu>
          <el-sub-menu index="training">
            <template #title
              ><el-icon><DocumentChecked /></el-icon>
              {{ $t('m.Training_Admin') }}</template
            >
            <el-menu-item index="/admin/training">{{
              $t('m.Training_List')
            }}</el-menu-item>
            <el-menu-item index="/admin/training/create">{{
              $t('m.Create_Training')
            }}</el-menu-item>
            <el-menu-item index="/admin/training/category">{{
              $t('m.Admin_Category')
            }}</el-menu-item>
          </el-sub-menu>
          <el-sub-menu index="contest">
            <template #title
              ><i class="fa fa-trophy fa-size" aria-hidden="true"></i
              >{{ $t('m.Contest_Admin') }}</template
            >
            <el-menu-item index="/admin/contest">{{
              $t('m.Contest_List')
            }}</el-menu-item>
            <el-menu-item index="/admin/contest/create">{{
              $t('m.Create_Contest')
            }}</el-menu-item>
          </el-sub-menu>
          <el-sub-menu index="assignment">
            <template #title
              ><el-icon><List /></el-icon>
              {{ $t('m.Assignment_Admin') }}</template
            >
            <el-menu-item index="/admin/assignment">{{
              $t('m.Assignment_List')
            }}</el-menu-item>
            <el-menu-item index="/admin/assignment/create">{{
              $t('m.Create_Assignment')
            }}</el-menu-item>
            <el-menu-item index="/admin/assignment/group">{{
              $t('m.Student_Group_Admin')
            }}</el-menu-item>
          </el-sub-menu>
          <el-sub-menu index="discussion">
            <template #title
              ><i class="fa fa-comments fa-size" aria-hidden="true"></i
              >{{ $t('m.Discussion') }}</template
            >
            <el-menu-item index="/admin/discussion">{{
              $t('m.Discussion_Admin')
            }}</el-menu-item>
          </el-sub-menu>
        </el-menu>
      </el-drawer>
    </div>
    <div class="content-app">
      <transition name="fadeInUp" mode="out-in">
        <router-view></router-view>
      </transition>
      <div class="footer">
        Powered by
        <a
          :href="websiteConfig.projectUrl"
          style="color:#1E9FFF"
          target="_blank"
          >{{ websiteConfig.projectName }}</a
        >
        <span style="margin-left:10px">
          <el-dropdown @command="changeWebLanguage" placement="top">
            <span class="el-dropdown-link" style="font-size:14px">
              <i class="fa fa-globe" aria-hidden="true">
                {{ getLanguageLabelByValue(this.webLanguage) }}</i
              ><el-icon ><ArrowUp /></el-icon>
            </span>
            <template #dropdown><el-dropdown-menu >
              <el-dropdown-item 
                  v-for="(lang, index) in languages"
                  :key="index"
                  :command="lang.value">{{ lang.label }}
              </el-dropdown-item>
            </el-dropdown-menu></template>
          </el-dropdown>
        </span>
      </div>
    </div>

    <el-dialog title="Latex Editor" v-model="katexVisible" width="350px">
      <KatexEditor></KatexEditor>
    </el-dialog>
  </div>
</template>

<script>
import { mapGetters } from 'vuex';
import api from '@/common/api';
import mMessage from '@/common/message';
import Avatar from '@/components/common/Avatar.vue';
import { languages, getLangLabelByValue } from '@/i18n';
import backstage from '@/assets/backstage.png'
import KatexEditor from '@/components/admin/KatexEditor.vue';
export default {
  name: 'app',
  mounted() {
    this.languages = languages;
    this.currentPath = this.$route.path;
    this.getBreadcrumb();
    window.onresize = () => {
      this.page_width();
    };
    this.page_width();
  },
  data() {
    return {
      openusermenu: false,
      openSideMenu: '',
      katexVisible: false,
      opendrawer: false,
      mobileNar: false,
      currentPath: '',
      routeList: [],
      imgUrl: backstage,
      languages:[]
    };
  },
  components: {
    KatexEditor,
    Avatar,
  },
  methods: {
    handleCommand(command) {
      if (command === 'logout') {
        api.admin_logout().then((res) => {
          this.$router.push({ path: '/admin/login' });
          mMessage.success(this.$i18n.t('m.Log_Out_Successfully'));
          this.$store.commit('clearUserInfoAndToken');
        });
      }
    },
    page_width() {
      let screenWidth = window.screen.width;
      if (screenWidth < 992) {
        this.mobileNar = true;
      } else {
        this.mobileNar = false;
      }
    },
    getBreadcrumb() {
      let matched = this.$route.matched.filter((item) => item.meta.title); //获取路由信息，并过滤保留路由标题信息存入数组
      this.routeList = matched;
    },
    changeWebLanguage(language) {
      this.$store.commit('changeWebLanguage', { language: language });
    },
    getLanguageLabelByValue(value){
      return getLangLabelByValue(value);
    }
  },
  computed: {
    ...mapGetters([
      'userInfo',
      'isSuperAdmin',
      'isProblemAdmin',
      'isAuthenticated',
      'websiteConfig',
      'webLanguage',
    ]),
    'window.screen.width'(newVal, oldVal) {
      if (newVal < 992) {
        this.mobileNar = true;
      } else {
        this.mobileNar = false;
      }
    },
  },
  watch: {
    $route() {
      this.getBreadcrumb(); //监听路由变化
    },
  },
};
</script>

<style scoped>
.vertical_menu {
  overflow: auto;
  width: 15%;
  height: 100%;
  position: fixed !important;
  z-index: 100;
  top: 0;
  bottom: 0;
  left: 0;
}
.vertical_menu .logo {
  margin: 20px 0;
  text-align: center;
  cursor: pointer;
}
.vertical_menu .logo img {
  background-color: #fff;
  border: 3px solid #fff;
  width: 110px;
  height: 110px;
}
.fa-size {
  text-align: center;
  font-size: 18px;
  vertical-align: middle;
  margin-right: 5px;
  width: 24px;
}
a {
  background-color: transparent;
}

a:active,
a:hover {
  outline-width: 0;
}

img {
  border-style: none;
}

.admin-container {
  overflow: auto;
  font-weight: 400;
  height: 100%;
  -webkit-font-smoothing: antialiased;
  background-color: #eff3f5;
  overflow-y: auto;
}
.breadcrumb-container {
  padding: 17px;
  background-color: #fff;
}
* {
  box-sizing: border-box;
}

#header {
  text-align: right;
  margin-left: 15%;
  padding-right: 30px;
  line-height: 50px;
  height: 50px;
  background: #f9fafc;
}
.footer {
  margin: 15px;
  text-align: center;
  font-size: small;
}
@media screen and (max-width: 992px) {
  .content-app {
    padding: 0 5px;
    margin-top: 20px;
  }
}
@media screen and (min-width: 992px) {
  .content-app {
    margin-top: 10px;
    margin-right: 10px;
    margin-left: calc(20% + 10px);;
  }
  .vertical_menu {
    width: 20%;
  }
  #header {
    margin-left: 20%;
  }
}
@media screen and (min-width: 1150px) {
  .content-app {
    margin-top: 10px;
    margin-right: 10px;
    margin-left: 220px;
  }
  .vertical_menu {
    width: 210px;
  }
  #header {
    margin-left: 210px;
  }
}


@keyframes fadeInUp {
  from {
    opacity: 0;
    transform: translate(0, 30px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

.fadeInUp-enter-active {
  animation: fadeInUp 0.8s;
}

.katex-editor {
  margin-right: 5px;
  cursor: pointer;
  vertical-align: middle;
  margin-right: 10px;
}
.drop-avatar {
  vertical-align: middle;
  margin-right: 10px;
}
.mobile-nav {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 200;
  background: #fff;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.08);
}
.mobile-nav-bar {
  display: flex;
  align-items: center;
  height: 56px;
  padding: 0 8px;
}
.mobile-menu-btn {
  font-size: 22px;
  padding: 8px;
}
.mobile-title {
  flex: 1;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 0 8px;
}
.mobile-nav-actions {
  display: flex;
  align-items: center;
}
.mobile-icon-btn {
  font-size: 18px;
  padding: 8px;
  cursor: pointer;
}
.mobile-avatar-btn {
  display: inline-flex;
  align-items: center;
  padding: 8px;
  cursor: pointer;
  font-size: 14px;
  color: #303133;
}
.mobile-nav-placeholder {
  height: 56px;
}
.mobile-drawer :deep(.el-drawer__body) {
  padding: 0;
}
</style>
