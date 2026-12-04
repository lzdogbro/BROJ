<template>
  <main class="callback">
    <p role="status">{{ message }}</p>
    <el-button v-if="failed" @click="$router.replace('/home')">返回首页重新登录</el-button>
  </main>
</template>
<script>
import axios from 'axios'
import { consumeCasdoorCallback } from '@/common/casdoor'
export default {
  data: () => ({ message: '正在完成登录…', failed: false }),
  async mounted() {
    try {
      const pending = consumeCasdoorCallback(window.location.search)
      // Remove the authorization code before any navigation or subsequent request.
      window.history.replaceState({}, '', '/auth/callback')
      const res = await axios.post('/api/auth/casdoor/callback', { code: pending.code, state: pending.state })
      if (!res.headers.authorization || res.data.status !== 200) throw new Error('认证失败，请重新登录。')
      this.$store.commit('changeUserToken', res.headers.authorization)
      await this.$store.dispatch('setUserInfo', res.data.data)
      this.$store.commit('changeModalStatus', { visible: false })
      if (pending.destination.startsWith('/admin') && !this.$store.getters.isAdminRole) {
        this.message = '已登录，但此账号没有 OJ 管理权限。'
        this.failed = true
        return
      }
      await this.$router.replace(pending.destination)
    } catch (error) {
      window.history.replaceState({}, '', '/auth/callback')
      this.message = error.response?.data?.msg || error.data?.msg || error.message || '登录失败，请重新登录。'
      this.failed = true
    }
  },
}
</script>
<style scoped>
.callback { margin: 80px auto; max-width: 600px; text-align: center; }
</style>
