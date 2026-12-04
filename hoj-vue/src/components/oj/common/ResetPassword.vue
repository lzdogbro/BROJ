<template>
  <AuthGateway>
  <!-- 统一认证模式：全流程留在 OJ，两步完成（发验证码 → 输码 + 新密码） -->
  <div v-if="casdoorEnabled">
    <el-radio-group v-model="channel" style="margin-bottom: 12px">
      <el-radio-button label="email">邮箱找回</el-radio-button>
      <el-radio-button label="phone" :disabled="!smsReady">手机号找回</el-radio-button>
    </el-radio-group>
    <el-form
      :model="casdoorForm"
      :rules="casdoorRules"
      ref="casdoorForm"
    >
      <el-form-item prop="account">
        <el-input
          v-model="casdoorForm.account"
          :prefix-icon="$icons.UserFilled"
          :placeholder="channel === 'phone' ? '用户名或手机号' : '用户名或邮箱'"
        ></el-input>
      </el-form-item>
      <el-form-item prop="code" v-if="codeSent">
        <el-input
          v-model="casdoorForm.code"
          :prefix-icon="$icons.CircleCheck"
          :placeholder="channel === 'phone' ? '6 位短信验证码' : '6 位邮箱验证码'"
        >
          <template #append>
            <el-button
              @click="sendCode"
              :loading="sending"
              :disabled="countdown > 0"
            >
              {{ countdown > 0 ? countdown + 's' : '重新发送' }}
            </el-button>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item prop="password" v-if="codeSent">
        <el-input
          v-model="casdoorForm.password"
          type="password"
          :prefix-icon="$icons.Lock"
          placeholder="新密码（8~64 位）"
        ></el-input>
      </el-form-item>
      <el-form-item prop="passwordAgain" v-if="codeSent">
        <el-input
          v-model="casdoorForm.passwordAgain"
          type="password"
          :prefix-icon="$icons.Lock"
          placeholder="确认新密码"
        ></el-input>
      </el-form-item>
    </el-form>
    <el-alert
      v-if="channel === 'email' && !emailReady"
      title="本站暂未配置邮件服务，请联系管理员重置密码"
      type="warning"
      :closable="false"
      show-icon
    >
    </el-alert>
    <el-alert
      v-if="channel === 'phone' && !smsReady"
      title="本站暂未配置短信服务，请联系管理员重置密码"
      type="warning"
      :closable="false"
      show-icon
    >
    </el-alert>
    <div class="footer">
      <el-button
        v-if="!codeSent"
        type="primary"
        :loading="sending"
        :disabled="channel === 'email' ? !emailReady : !smsReady"
        @click="sendCode"
        >发送验证码</el-button
      >
      <el-button
        v-else
        type="primary"
        :loading="submitting"
        @click="submitReset"
        >重置密码</el-button
      >
      <el-link type="primary" @click="switchMode('Login')">{{
        $t('m.Remember_Passowrd_To_Login')
      }}</el-link>
    </div>
  </div>
  <!-- 本地认证模式：保留原“邮箱重置链接”流程 -->
  <div v-else>
    <el-form :model="formResetPassword" :rules="rules" ref="formResetPassword">
      <el-form-item prop="email">
        <el-input
          v-model="formResetPassword.email"
          :prefix-icon="$icons.Message"
          :placeholder="$t('m.Reset_Password_Email')"
        >
        </el-input>
      </el-form-item>
      <el-form-item prop="captcha">
        <div id="captcha">
          <div id="captchaCode">
            <el-input
              v-model="formResetPassword.captcha"
              :prefix-icon="$icons.CircleCheck"
              :placeholder="$t('m.Reset_Password_Captcha')"
            ></el-input>
          </div>
          <div id="captchaImg">
            <el-tooltip content="Click to refresh" placement="top">
              <img :src="captchaSrc" @click="getCaptcha" />
            </el-tooltip>
          </div>
        </div>
      </el-form-item>
    </el-form>
    <div class="footer">
      <el-button
        type="primary"
        @click="handleResetPwd"
        :loading="btnResetPwdLoading"
        :disabled="btnResetPwdDisabled"
      >
        {{ resetText }}
      </el-button>
      <el-link type="primary" @click="switchMode('Login')">{{
        $t('m.Remember_Passowrd_To_Login')
      }}</el-link>
    </div>
  </div>
  </AuthGateway>
</template>
<script>
import AuthGateway from '@/components/oj/common/AuthGateway.vue';
import { mapGetters, mapActions } from 'vuex';
import api from '@/common/api';
import mMessage from '@/common/message';
import { getCasdoorConfig } from '@/common/casdoor';
export default {
  components: { AuthGateway },
  data() {
    const CheckEmailNotExist = (rule, value, callback) => {
      api.checkUsernameOrEmail(undefined, value).then(
        (res) => {
          if (res.data.data.email === false) {
            callback(new Error(this.$i18n.t('m.The_email_does_not_exists')));
          } else {
            callback();
          }
        },
        (_) => callback()
      );
    };
    const CheckAgainPassword = (rule, value, callback) => {
      if (value !== this.casdoorForm.password) {
        callback(new Error(this.$i18n.t('m.Password_does_not_match')));
      } else {
        callback();
      }
    };
    return {
      // 统一认证（Casdoor）模式
      casdoorEnabled: false,
      emailReady: false,
      smsReady: false,
      channel: 'email',
      codeSent: false,
      sending: false,
      submitting: false,
      countdown: 0,
      casdoorForm: {
        account: '',
        code: '',
        password: '',
        passwordAgain: '',
      },
      casdoorRules: {
        account: [
          {
            required: true,
            message: '请输入用户名或邮箱',
            trigger: 'blur',
          },
        ],
        code: [
          {
            required: true,
            message: '请输入邮箱验证码',
            trigger: 'blur',
          },
          {
            pattern: /^\d{6}$/,
            message: '验证码为 6 位数字',
            trigger: 'blur',
          },
        ],
        password: [
          {
            required: true,
            message: '请输入新密码',
            trigger: 'blur',
          },
          {
            min: 8,
            max: 64,
            message: '密码长度应为 8~64 位',
            trigger: 'blur',
          },
        ],
        passwordAgain: [
          {
            required: true,
            message: '请再次输入新密码',
            trigger: 'blur',
          },
          { validator: CheckAgainPassword, trigger: 'blur' },
        ],
      },
      // 本地认证模式（沿用原逻辑）
      resetText: 'Send Password Reset Email',
      btnResetPwdLoading: false,
      btnResetPwdDisabled: false,
      captchaSrc: '',
      formResetPassword: {
        captcha: '',
        email: '',
        captchaKey: '',
      },
      rules: {
        captcha: [
          {
            required: true,
            message: this.$i18n.t('m.Code_Check_Required'),
            trigger: 'blur',
            min: 1,
            max: 8,
          },
        ],
        email: [
          {
            required: true,
            message: this.$i18n.t('m.Email_Check_Required'),
            type: 'email',
            trigger: 'blur',
          },
          { validator: CheckEmailNotExist, trigger: 'blur' },
        ],
      },
    };
  },
  mounted() {
    getCasdoorConfig()
      .then((config) => {
        this.casdoorEnabled = !!(config && config.enabled);
        this.emailReady = !!(config && config.emailReady);
        this.smsReady = !!(config && config.smsReady);
      })
      .catch(() => {})
      .finally(() => {
        if (!this.casdoorEnabled) {
          this.resetText = this.$i18n.t('m.Send_Password_Reset_Email');
          this.getCaptcha();
        }
      });
    if (this.time != 90 && this.time != 0) {
      this.btnResetPwdDisabled = true;
      this.countDown();
    }
  },
  methods: {
    ...mapActions(['changeModalStatus', 'changeResetTimeOut', 'startTimeOut']),
    switchMode(mode) {
      this.changeModalStatus({
        mode,
        visible: true,
      });
    },
    sendCode() {
      const account = (this.casdoorForm.account || '').trim();
      if (!account) {
        mMessage.error('请输入用户名或邮箱');
        return;
      }
      if (this.channel === 'phone' && !this.smsReady) {
        mMessage.error('本站暂未配置短信服务，请联系管理员');
        return;
      }
      this.sending = true;
      api.casdoorForgotRequest({ account, channel: this.channel }).then(
        () => {
          this.sending = false;
          this.codeSent = true;
          this.startCountdown(60);
          mMessage.success('如果该账号已绑定邮箱，验证码已发送，请查收');
        },
        (_) => {
          this.sending = false;
        }
      );
    },
    startCountdown(seconds) {
      this.countdown = seconds;
      const timer = setInterval(() => {
        this.countdown -= 1;
        if (this.countdown <= 0) clearInterval(timer);
      }, 1000);
    },
    submitReset() {
      this.$refs['casdoorForm'].validate((valid) => {
        if (!valid) return;
        this.submitting = true;
        api
          .casdoorForgotConfirm({
            account: this.casdoorForm.account.trim(),
            channel: this.channel,
            code: this.casdoorForm.code,
            password: this.casdoorForm.password,
          })
          .then(
            () => {
              this.submitting = false;
              mMessage.success('密码已重置，请使用新密码登录');
              this.casdoorForm = {
                account: '',
                code: '',
                password: '',
                passwordAgain: '',
              };
              this.codeSent = false;
              this.switchMode('Login');
            },
            (_) => {
              this.submitting = false;
            }
          );
      });
    },
    getCaptcha() {
      api.getCaptcha().then((res) => {
        this.captchaSrc = res.data.data.img;
        this.formResetPassword.captchaKey = res.data.data.captchaKey;
      });
    },
    countDown() {
      let i = this.time;
      this.resetText = i + 's, ' + this.$i18n.t('m.Waiting_Can_Resend_Email');
      if (i == 0) {
        this.btnResetPwdDisabled = false;
        this.resetText = this.$i18n.t('m.Send_Password_Reset_Email');
        return;
      }
      setTimeout(() => {
        this.countDown();
      }, 1000);
    },
    handleResetPwd() {
      this.$refs['formResetPassword'].validate((valid) => {
        if (valid) {
          this.resetText = 'Waiting...';
          mMessage.info(this.$i18n.t('m.The_system_is_processing'));
          this.btnResetPwdLoading = true;
          this.btnResetPwdDisabled = true;
          api.applyResetPassword(this.formResetPassword).then(
            (res) => {
              mMessage.message(
                'success',
                this.$i18n.t('m.ResetPwd_Send_Email_Msg'),
                10000
              );
              this.countDown();
              this.startTimeOut({ name: 'resetTimeOut' });
              this.btnResetPwdLoading = false;
              this.formResetPassword.captcha = '';
              this.formResetPassword.captchaKey = '';
              this.getCaptcha();
            },
            (err) => {
              this.formResetPassword.captcha = '';
              this.formResetPassword.captchaKey = '';
              this.btnResetPwdLoading = false;
              this.btnResetPwdDisabled = false;
              this.resetText = this.$i18n.t('m.Send_Password_Reset_Email');
              this.getCaptcha();
            }
          );
        }
      });
    },
  },
  computed: {
    ...mapGetters(['resetTimeOut', 'modalStatus']),
    time: {
      get() {
        return this.resetTimeOut;
      },
      set(value) {
        this.changeResetTimeOut({ time: value });
      },
    },
  },
};
</script>
<style scoped>
#captcha {
  display: flex;
  flex-wrap: nowrap;
  justify-content: space-between;
  width: 100%;
  height: 36px;
}
#captchaCode {
  flex: auto;
}
#captchaImg {
  margin-left: 10px;
  padding: 3px;
  flex: initial;
}

.footer {
  overflow: auto;
  margin-top: 20px;
  margin-bottom: -15px;
  text-align: center;
}
:deep(.el-button--primary){
  margin: 0 0 15px 0;
  width: 100%;
}

:deep(.el-form-item__content){
  margin-left: 0px !important;
}
</style>
