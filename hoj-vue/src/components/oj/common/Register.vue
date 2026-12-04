<template>
  <AuthGateway>
  <div>
    <el-alert
      v-if="!websiteConfig.register"
      title="本平台为邀请制：账号由管理员开通"
      type="info"
      :closable="false"
      show-icon
      style="margin-bottom: 16px"
    ></el-alert>
    <el-form
      :model="registerForm"
      :rules="rules"
      ref="registerForm"
      :disabled="!websiteConfig.register"
    >
      <el-form-item prop="username">
        <el-input
          v-model="registerForm.username"
          :prefix-icon="$icons.UserFilled"
          :placeholder="$t('m.Register_Username')"
          @keyup.enter="handleRegister"
          width="100%"
        ></el-input>
      </el-form-item>

      <el-form-item prop="displayName">
        <el-input
          v-model="registerForm.displayName"
          :prefix-icon="$icons.UserFilled"
          placeholder="昵称（可选，默认同用户名）"
          @keyup.enter="handleRegister"
        ></el-input>
      </el-form-item>

      <el-form-item prop="password">
        <el-input
          v-model="registerForm.password"
          :prefix-icon="$icons.Lock"
          :placeholder="$t('m.Register_Password')"
          @keyup.enter="handleRegister"
          type="password"
        ></el-input>
      </el-form-item>
      <el-form-item prop="passwordAgain">
        <el-input
          v-model="registerForm.passwordAgain"
          :prefix-icon="$icons.Lock"
          :placeholder="$t('m.Register_Password_Again')"
          @keyup.enter="handleRegister"
          type="password"
        ></el-input>
      </el-form-item>
    </el-form>
    <div class="footer" v-if="websiteConfig.register">
      <el-button
        type="primary"
        @click="handleRegister()"
        :loading="btnRegisterLoading"
      >
        {{ $t('m.Register_Btn') }}
      </el-button>
      <el-link type="primary" @click="switchMode('Login')">{{
        $t('m.Register_Already_Registed')
      }}</el-link>
    </div>
  </div>
  </AuthGateway>
</template>
<script>
import AuthGateway from '@/components/oj/common/AuthGateway.vue';
import { mapActions, mapGetters } from 'vuex';
import api from '@/common/api';
import mMessage from '@/common/message';
export default {
  components: { AuthGateway },
  data() {
    const CheckUsername = (rule, value, callback) => {
      const v = value || '';
      const hasCjk = /[\u4e00-\u9fa5]/.test(v);
      const ok = hasCjk
        ? /^[\u4e00-\u9fa5]{2,20}$/.test(v)
        : /^[A-Za-z0-9_]{1,20}$/.test(v);
      if (!ok) {
        callback(new Error('用户名需为 1-20 位字母、数字或下划线，或 2-20 位纯汉字'));
      } else {
        callback();
      }
    };
    const CheckAgainPassword = (rule, value, callback) => {
      if (value !== this.registerForm.password) {
        callback(new Error(this.$i18n.t('m.Password_does_not_match')));
      } else {
        callback();
      }
    };
    return {
      btnRegisterLoading: false,
      registerForm: {
        username: '',
        displayName: '',
        password: '',
        passwordAgain: '',
      },
      rules: {
        username: [
          {
            required: true,
            message: this.$i18n.t('m.Username_Check_Required'),
            trigger: 'blur',
          },
          { validator: CheckUsername, trigger: 'blur' },
        ],
        password: [
          {
            required: true,
            message: this.$i18n.t('m.Password_Check_Required'),
            trigger: 'blur',
          },
          {
            min: 8,
            max: 64,
            message: '密码长度应为 8~64 位',
            trigger: 'blur',
          },
          {
            required: true,
            pattern: /^\S+$/,
            message: '密码不能包含空格',
            trigger: 'blur',
          },
        ],
        passwordAgain: [
          {
            required: true,
            message: this.$i18n.t('m.Password_Again_Check_Required'),
            trigger: 'blur',
          },
          { validator: CheckAgainPassword, trigger: 'blur' },
        ],
      },
    };
  },
  computed: {
    ...mapGetters(['websiteConfig']),
  },
  methods: {
    ...mapActions(['changeModalStatus']),
    switchMode(mode) {
      this.changeModalStatus({
        mode,
        visible: true,
      });
    },
    handleRegister() {
      this.$refs['registerForm'].validate((valid) => {
        if (!valid) return;
        this.btnRegisterLoading = true;
        api
          .registerCasdoor({
            username: this.registerForm.username,
            displayName:
              this.registerForm.displayName || this.registerForm.username,
            password: this.registerForm.password,
          })
          .then(
            (res) => {
              this.btnRegisterLoading = false;
              const jwt = res.headers['authorization'];
              if (jwt) {
                this.$store.commit('changeUserToken', jwt);
                this.$store.dispatch('setUserInfo', res.data.data);
              }
              this.changeModalStatus({ visible: false });
              mMessage.success('注册成功，已自动登录！');
            },
            (_) => {
              this.btnRegisterLoading = false;
            }
          );
      });
    },
  },
};
</script>
<style scoped>
.footer {
  overflow: auto;
  margin-top: 20px;
  margin-bottom: -15px;
  text-align: center;
}
:deep(.footer .el-button--primary){
  margin: 0 0 15px 0;
  width: 100%;
}

:deep(.el-form-item__content){
  margin-left: 0px !important;
}
</style>
