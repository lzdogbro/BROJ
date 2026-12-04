<template>
  <section class="login-card"><div class="eyebrow">学习，从一道题开始</div><h1>{{ brand.name }}</h1><p>使用与 BROJ 相同的账号登录</p>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <p v-if="callback && busy">正在完成统一登录…</p>
    <template v-else>
      <el-button v-if="casdoor" type="primary" size="large" :loading="busy" @click="sso">前往统一认证中心</el-button>
      <el-form v-else @submit.prevent="login" label-position="top">
        <el-form-item label="用户名"><el-input v-model="username" autocomplete="username" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="password" type="password" autocomplete="current-password" show-password /></el-form-item>
        <el-button type="primary" native-type="submit" :loading="busy" :disabled="!username || !password">登录</el-button>
      </el-form>
    </template>
  </section>
</template>
<script setup>
import { ref, inject, onMounted } from 'vue'
import { useRouter,useRoute } from 'vue-router'
import { api,acceptLogin } from '../api'
import { startCasdoorLogin,consumeCasdoorCallback,safeDestination } from '../casdoor'
const brand=inject('brand'),router=useRouter(),route=useRoute()
const username=ref(''),password=ref(''),busy=ref(false),error=ref(''),casdoor=ref(false),callback=ref(route.path==='/auth/callback')
onMounted(async()=>{
 try{
  casdoor.value=(await api.get('/api/auth/casdoor/config')).data.data.enabled
  if(callback.value){busy.value=true;const pending=consumeCasdoorCallback(location.search);history.replaceState({},'', '/auth/callback');await acceptLogin(await api.post('/api/auth/casdoor/callback',{code:pending.code,state:pending.state}));await router.replace(pending.destination)}
 }catch(e){error.value=e.message;history.replaceState({},'',route.path)}finally{busy.value=false}
})
async function sso(){busy.value=true;error.value='';try{await startCasdoorLogin(route.query.next)}catch(e){error.value=e.message;busy.value=false}}
async function login(){busy.value=true;error.value='';try{await acceptLogin(await api.post('/api/login',{username:username.value,password:password.value}));password.value='';await router.replace(safeDestination(route.query.next))}catch(e){error.value=e.message}finally{busy.value=false}}
</script>
