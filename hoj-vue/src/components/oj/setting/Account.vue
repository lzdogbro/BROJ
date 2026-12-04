<template>
  <AuthGateway account>
  <div class="setting-main">
    <el-row :gutter="20">
      <el-col :sm="24" :md="10" :lg="10">
        <div class="left">
          <p class="section-title">{{ $t('m.Change_Password') }}</p>
          <el-form
            class="setting-content"
            ref="formPassword"
            :model="formPassword"
            :rules="rulePassword"
          >
            <el-form-item :label="$t('m.Old_Password')" prop="oldPassword">
              <el-input v-model="formPassword.oldPassword" type="password" />
            </el-form-item>
            <el-form-item :label="$t('m.New_Password')" prop="newPassword">
              <el-input v-model="formPassword.newPassword" type="password" />
            </el-form-item>
            <el-form-item
              :label="$t('m.Confirm_New_Password')"
              prop="againPassword"
            >
              <el-input v-model="formPassword.againPassword" type="password" />
            </el-form-item>
          </el-form>
          <el-popover
            placement="top"
            width="350"
            v-model="visible.passwordSlideBlock"
            trigger="click"
          >
            <template #reference><el-button
              type="primary"
              
              :loading="loading.btnPassword"
              :disabled="disabled.btnPassword"
              >{{ $t('m.Update_Password') }}</el-button
            ></template>
            <slide-verify
              :l="42"
              :r="10"
              :w="325"
              :h="100"
              :accuracy="3"
              :imgs="imgs"
              @success="changePassword"
              @again="onAgain('password')"
              :slider-text="$t('m.Slide_Verify')"
              ref="passwordSlideBlock"
              v-show="!verify.passwordSuccess"
            >
            </slide-verify>
            <el-alert
              :title="$t('m.Slide_Verify_Success')"
              type="success"
              :description="verify.passwordMsg"
              v-show="verify.passwordSuccess"
              :center="true"
              :closable="false"
              show-icon
            >
            </el-alert>
          </el-popover>
        </div>
        <el-alert
          v-show="visible.passwordAlert.show"
          :title="visible.passwordAlert.title"
          :type="visible.passwordAlert.type"
          :description="visible.passwordAlert.description"
          :closable="false"
          effect="dark"
          style="margin-top:15px"
          show-icon
        >
        </el-alert>
      </el-col>
      <el-col :md="4" :lg="4">
        <div class="separator hidden-md-and-down"></div>
        <p></p>
      </el-col>
      <el-col :sm="24" :md="10" :lg="10">
        <div class="right">
          <p class="section-title">{{ $t('m.Change_Email') }}</p>
          <el-form
            class="setting-content"
            ref="formEmail"
            :model="formEmail"
            :rules="ruleEmail"
          >
            <el-form-item
              v-if="!casdoorEnabled"
              :label="$t('m.Current_Password')"
              prop="password"
            >
              <el-input v-model="formEmail.password" type="password" />
            </el-form-item>
            <el-form-item v-if="!casdoorEnabled" :label="$t('m.Old_Email')">
              <el-input v-model="formEmail.oldEmail" disabled />
            </el-form-item>
            <el-form-item :label="$t('m.New_Email')" prop="newEmail">
              <el-input v-model="formEmail.newEmail">
                <template #append><el-button 
                @click="getChangeEmailCode"
                :loading="loading.btnSendEmail"
                :icon="$icons.Message">
                {{$t('m.Get_Captcha')}}
              </el-button></template>
              </el-input>
            </el-form-item>
            <el-form-item :label="$t('m.Captcha')" prop="code">
              <el-input v-model="formEmail.code" />
            </el-form-item>
          </el-form>
          <el-popover
            placement="top"
            width="350"
            v-model="visible.emailSlideBlock"
            trigger="click"
          >
            <template #reference><el-button
              type="primary"
              
              :loading="loading.btnEmailLoading"
              :disabled="disabled.btnEmail"
              >{{ $t('m.Update_Email') }}</el-button
            ></template>
            <slide-verify
              :l="42"
              :r="10"
              :w="325"
              :h="100"
              :accuracy="3"
              :imgs="imgs"
              @success="changeEmail"
              @again="onAgain('email')"
              :slider-text="$t('m.Slide_Verify')"
              ref="emailSlideBlock"
              v-show="!verify.emailSuccess"
            >
            </slide-verify>
            <el-alert
              :title="$t('m.Slide_Verify_Success')"
              type="success"
              :description="verify.emailMsg"
              v-show="verify.emailSuccess"
              :center="true"
              :closable="false"
              show-icon
            >
            </el-alert>
          </el-popover>
        </div>
        <el-alert
          v-show="visible.emailAlert.show"
          :title="visible.emailAlert.title"
          :type="visible.emailAlert.type"
          :description="visible.emailAlert.description"
          :closable="false"
          effect="dark"
          style="margin-top:15px"
          show-icon
        >
        </el-alert>
      </el-col>
    </el-row>

      <el-card v-if="casdoorEnabled" style="margin-top:15px">
        <template #header>
          <span class="panel-title">绑定手机号（找回密码）</span>
        </template>
        <el-form :model="formPhone" label-width="100px">
          <el-form-item label="当前手机号">
            <el-input :model-value="currentPhone || '未绑定'" disabled />
          </el-form-item>
          <el-form-item label="新手机号">
            <el-input v-model="formPhone.phone" maxlength="11" placeholder="11 位手机号">
              <template #append>
                <el-button @click="sendPhoneCode" :loading="loading.btnSendSms"
                  :disabled="phoneCountdown > 0">
                  {{ phoneCountdown > 0 ? phoneCountdown + 's' : '发送验证码' }}
                </el-button>
              </template>
            </el-input>
          </el-form-item>
          <el-form-item label="验证码">
            <el-input v-model="formPhone.code" maxlength="6" placeholder="6 位短信验证码" />
          </el-form-item>
        </el-form>
        <el-button type="primary" :loading="loading.btnPhone" @click="savePhone">保存手机号</el-button>
        <el-alert v-if="!smsReady" title="本站暂未配置短信服务，请联系管理员" type="warning"
          :closable="false" show-icon style="margin-top:10px" />
      </el-card>
  </div>
  </AuthGateway>
</template>

<script>
import AuthGateway from '@/components/oj/common/AuthGateway.vue';
import api from '@/common/api';
import myMessage from '@/common/message';
import { getCasdoorConfig } from '@/common/casdoor';
import SlideVerify from '@/components/common/SlideVerify.vue';
export default {
  components: { AuthGateway, SlideVerify },
  data() {
    const oldPasswordCheck = [
      {
        required: true,
        trigger: 'blur',
        message: this.$i18n.t('m.The_current_password_cannot_be_empty'),
      },
      {
        trigger: 'blur',
        min: 6,
        max: 20,
        message: this.$i18n.t('m.Password_Check_Between'),
      },
    ];
    const CheckAgainPassword = (rule, value, callback) => {
      if (value !== this.formPassword.newPassword) {
        callback(new Error(this.$i18n.t('m.Password_does_not_match')));
      }
      callback();
    };
    const CheckNewPassword = (rule, value, callback) => {
      if (this.formPassword.oldPassword !== '') {
        if (this.formPassword.oldPassword === this.formPassword.newPassword) {
          callback(
            new Error(this.$i18n.t('m.The_new_password_does_not_change'))
          );
        } else {
          // 对第二个密码框再次验证
          this.$refs.formPassword.validateField('again_password');
        }
      }
      callback();
    };
    const CheckEmail = (rule, value, callback) => {
      if (this.formEmail.oldEmail !== '') {
        if (this.formEmail.oldEmail === this.formEmail.newEmail) {
          callback(new Error(this.$i18n.t('m.The_new_email_does_not_change')));
        }
      }
      callback();
    };
    return {
      loading: {
        btnPassword: false,
        btnEmail: false,
        btnSendEmail: false,
        btnSendSms: false,
        btnPhone: false,
      },
      disabled: {
        btnPassword: false,
        btnEmail: false,
      },
      verify: {
        passwordSuccess: false,
        passwordMsg: '',
        emailSuccess: false,
        emailMsg: '',
      },
      visible: {
        passwordAlert: {
          type: 'success',
          show: false,
          title: '',
          description: '',
        },
        emailAlert: {
          type: 'success',
          show: false,
          title: '',
          description: '',
        },
        passwordSlideBlock: false,
        emailSlideBlock: false,
      },
      formPassword: {
        oldPassword: '',
        newPassword: '',
        againPassword: '',
      },
      formEmail: {
        password: '',
        oldEmail: '',
        newEmail: '',
      },
      casdoorEnabled: false,
      formPhone: {
        phone: '',
        code: '',
      },
      currentPhone: '',
      smsReady: false,
      phoneCountdown: 0,
      rulePassword: {
        oldPassword: oldPasswordCheck,
        newPassword: [
          {
            required: true,
            trigger: 'blur',
            message: this.$i18n.t('m.The_new_password_cannot_be_empty'),
          },
          {
            trigger: 'blur',
            min: 6,
            max: 20,
            message: this.$i18n.t('m.Password_Check_Between'),
          },
          { validator: CheckNewPassword, trigger: 'blur' },
        ],
        againPassword: [
          {
            required: true,
            trigger: 'blur',
            message: this.$i18n.t('m.Password_Again_Check_Required'),
          },
          { validator: CheckAgainPassword, trigger: 'blur' },
        ],
      },
      ruleEmail: {
        password: oldPasswordCheck,
        newEmail: [
          {
            required: true,
            message: this.$i18n.t('m.Email_Check_Required'),
            trigger: 'blur',
          },
          {
            type: 'email',
            trigger: 'change',
            message: this.$i18n.t('m.Email_Check_Format'),
          },
          { validator: CheckEmail, trigger: 'blur' },
        ],
        code:[
          {
              required: true,
              message: this.$i18n.t('m.Code_Check_Required'),
              trigger: 'blur',
          },
        ]
      },
      imgs:[
        "https://picsum.photos/325/100?random=1",
        "https://picsum.photos/325/100?random=2",
        "https://picsum.photos/325/100?random=3",
        "https://picsum.photos/325/100?random=4",
        "https://picsum.photos/325/100?random=5",
        "https://picsum.photos/325/100?random=6",
        "https://picsum.photos/325/100?random=7",
        "https://picsum.photos/325/100?random=8",
        "https://picsum.photos/325/100?random=9",
        "https://picsum.photos/325/100?random=10"
      ]
    };
  },
  mounted() {
    this.formEmail.oldEmail = this.$store.getters.userInfo.email || '';
    getCasdoorConfig()
      .then((config) => {
        this.casdoorEnabled = !!(config && config.enabled);
        this.smsReady = !!(config && config.smsReady);
        if (this.casdoorEnabled) {
          api
            .casdoorGetPhone()
            .then((res) => {
              const data = (res.data && res.data.data) || {};
              this.currentPhone = data.phone || '';
            })
            .catch(() => {});
        }
      })
      .catch(() => {});
  },
  methods: {
    changePassword(times) {
      this.verify.passwordSuccess = true;
      let time = (times / 1000).toFixed(1);
      this.verify.passwordMsg = 'Total time ' + time + 's';
      setTimeout(() => {
        this.visible.passwordSlideBlock = false;
        this.verify.passwordSuccess = false;
        // 无论后续成不成功，验证码滑动都要刷新
        this.$refs.passwordSlideBlock.reset();
      }, 1000);

      this.$refs['formPassword'].validate((valid) => {
        if (valid) {
          this.loading.btnPassword = true;
          let data = Object.assign({}, this.formPassword);
          delete data.againPassword;
          api.changePassword(data).then(
            (res) => {
              this.loading.btnPassword = false;
              if (res.data.data.code == 200) {
                myMessage.success(this.$i18n.t('m.Update_Successfully'));
                this.visible.passwordAlert = {
                  show: true,
                  title: this.$i18n.t('m.Update_Successfully'),
                  type: 'success',
                  description: res.data.data.msg,
                };
                setTimeout(() => {
                  this.visible.passwordAlert = false;
                  this.$router.push({ name: 'Logout' });
                }, 5000);
              } else {
                myMessage.error(res.data.data.msg);
                this.visible.passwordAlert = {
                  show: true,
                  title: this.$i18n.t('m.Update_Failed'),
                  type: 'warning',
                  description: res.data.data.msg,
                };
                if (res.data.data.code == 403) {
                  this.visible.passwordAlert.type = 'error';
                  this.disabled.btnPassword = true;
                }
              }
            },
            (err) => {
              this.loading.btnPassword = false;
            }
          );
        }
      });
    },
    getChangeEmailCode(){
      if(!this.formEmail.newEmail){
        myMessage.error(this.$i18n.t('m.The_new_email_cannot_be_empty'));
      }
      var emailReg = /^(([^<>()\[\]\\.,;:\s@"]+(\.[^<>()\[\]\\.,;:\s@"]+)*)|(".+"))@((\[[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}])|(([a-zA-Z\-0-9]+\.)+[a-zA-Z]{2,}))$/;
      if (!emailReg.test(this.formEmail.newEmail)) {
        mMessage.error(this.$i18n.t('m.Email_Check_Format'));
        return;
      }
      if (this.formEmail.oldEmail === this.formEmail.newEmail) {
        myMessage.error(this.$i18n.t('m.The_new_email_does_not_change'));
      }
      this.loading.btnSendEmail = true;
      const request = this.casdoorEnabled
        ? api.casdoorBindEmailRequest({ email: this.formEmail.newEmail })
        : api.getChangeEmailCode(this.formEmail.newEmail);
      request.then((res)=>{
        myMessage.success(this.$i18n.t('m.Change_Send_Email_Msg'));
        this.$notify.success({
          title: this.$i18n.t('m.Success'),
          message: this.$i18n.t('m.Change_Send_Email_Msg'),
          duration: 5000,
          offset: 50
        });
        this.loading.btnSendEmail = false;
      },(_)=>{
        this.loading.btnSendEmail = false;
      })
    },
    changeEmail(times) {
      this.verify.emailSuccess = true;
      let time = (times / 1000).toFixed(1);
      this.verify.emailMsg = 'Total time ' + time + 's';
      setTimeout(() => {
        this.visible.emailSlideBlock = false;
        this.verify.emailSuccess = false;
        // 无论后续成不成功，验证码滑动都要刷新
        this.$refs.emailSlideBlock.reset();
      }, 1000);
      this.$refs['formEmail'].validate((valid) => {
        if (valid) {
          this.loading.btnEmail = true;
          if (this.casdoorEnabled) {
            api
              .casdoorBindEmailConfirm({
                email: this.formEmail.newEmail,
                code: this.formEmail.code,
              })
              .then(
                () => {
                  this.loading.btnEmail = false;
                  const userInfo = Object.assign({}, this.$store.getters.userInfo, {
                    email: this.formEmail.newEmail,
                  });
                  this.$store.dispatch('setUserInfo', userInfo);
                  this.formEmail.oldEmail = this.formEmail.newEmail;
                  this.formEmail.code = '';
                  this.visible.emailAlert = {
                    show: true,
                    title: this.$i18n.t('m.Update_Successfully'),
                    type: 'success',
                    description: '找回邮箱已更新，忘记密码时可用它接收验证码',
                  };
                  myMessage.success('找回邮箱已更新');
                },
                (_) => {
                  this.loading.btnEmail = false;
                }
              );
            return;
          }
          let data = Object.assign({}, this.formEmail);
          api.changeEmail(data).then(
            (res) => {
              this.loading.btnEmail = false;
              if (res.data.data.code == 200) {
                myMessage.success(this.$i18n.t('m.Update_Successfully'));
                this.visible.emailAlert = {
                  show: true,
                  title: this.$i18n.t('m.Update_Successfully'),
                  type: 'success',
                  description: res.data.data.msg,
                };
                // 更新本地缓存
                this.$store.dispatch('setUserInfo', res.data.data.userInfo);
                this.$refs['formEmail'].resetFields();
                this.formEmail.oldEmail = res.data.data.userInfo.email;
              } else {
                myMessage.error(res.data.data.msg);
                this.visible.emailAlert = {
                  show: true,
                  title: this.$i18n.t('m.Update_Failed'),
                  type: 'warning',
                  description: res.data.data.msg,
                };
                if (res.data.data.code == 403) {
                  this.visible.emailAlert.type = 'error';
                  this.disabled.btnEmail = true;
                }
              }
            },
            (err) => {
              this.loading.btnEmail = false;
            }
          );
        }
      });
    },
    sendPhoneCode() {
      const phone = (this.formPhone.phone || '').trim();
      if (!/^1[3-9]\d{9}$/.test(phone)) {
        myMessage.error('请输入正确的 11 位手机号');
        return;
      }
      if (!this.smsReady) {
        myMessage.error('本站暂未配置短信服务，请联系管理员');
        return;
      }
      this.loading.btnSendSms = true;
      api.casdoorBindPhoneRequest({ phone }).then(
        () => {
          this.loading.btnSendSms = false;
          myMessage.success('验证码已发送，请查收短信');
          this.phoneCountdown = 60;
          const timer = setInterval(() => {
            this.phoneCountdown -= 1;
            if (this.phoneCountdown <= 0) clearInterval(timer);
          }, 1000);
        },
        (_) => {
          this.loading.btnSendSms = false;
        }
      );
    },
    savePhone() {
      const phone = (this.formPhone.phone || '').trim();
      const code = (this.formPhone.code || '').trim();
      if (!/^1[3-9]\d{9}$/.test(phone)) {
        myMessage.error('请输入正确的 11 位手机号');
        return;
      }
      if (!/^\d{6}$/.test(code)) {
        myMessage.error('请输入 6 位短信验证码');
        return;
      }
      this.loading.btnPhone = true;
      api.casdoorBindPhoneConfirm({ phone, code }).then(
        () => {
          this.loading.btnPhone = false;
          this.currentPhone = phone;
          this.formPhone = { phone: '', code: '' };
          myMessage.success('手机号已绑定，可用它找回密码');
        },
        (_) => {
          this.loading.btnPhone = false;
        }
      );
    },
    onAgain(type) {
      if ((type = 'password')) {
        this.$refs.passwordSlideBlock.reset();
      } else {
        this.$refs.emailSlideBlock.reset();
      }
      myMessage.warning(this.$i18n.t('m.Guess_robot'));
    },
  },
};
</script>

<style scoped>
.section-title {
  font-size: 21px;
  font-weight: 500;
  padding-top: 10px;
  padding-bottom: 20px;
  line-height: 30px;
}
.left {
  text-align: center;
}
.right {
  text-align: center;
}
:deep(.el-input__inner){
  height: 32px;
}
:deep(.el-form-item__label){
  font-size: 12px;
  line-height: 20px;
}
.separator {
  display: block;
  position: absolute;
  top: 0;
  bottom: 0;
  left: 50%;
  border: 1px dashed #eee;
}
</style>
