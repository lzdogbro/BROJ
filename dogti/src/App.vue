<template>
  <header class="site-header">
    <router-link class="brand" to="/"><img v-if="brand.logo" :src="brand.logo" alt="站点 Logo" /><span v-else class="brand-icon">鲸</span>{{ brand.name }}</router-link>
    <nav v-if="session.user" aria-label="主导航">
      <router-link to="/problemset">题库</router-link><router-link to="/sets">题单与任务</router-link>
      <router-link to="/attempts">我的成绩</router-link><router-link to="/mistakes">错题本</router-link>
    </nav>
    <div class="account" v-if="session.user"><img v-if="session.user.avatar" :src="session.user.avatar" alt="头像" /><span>{{ session.user.username }}</span><el-tag size="small">{{ roles[session.user.role] }}</el-tag><el-button text @click="logout">退出</el-button></div>
  </header>
  <div v-if="canTeach()" class="manage-nav">
    <router-link to="/manage/questions">题目管理</router-link><router-link to="/manage/sets">题单与练习管理</router-link><router-link to="/review">阅卷中心</router-link>
    <router-link v-if="canAdmin()" to="/users">用户管理</router-link><router-link v-if="session.user.role === 'SUPER_ADMIN'" to="/settings">品牌设置</router-link>
  </div>
  <main><router-view :key="$route.path" /></main>
  <footer>{{ brand.name }} · {{ brand.description }}</footer>
</template>
<script setup>
import { provide, reactive, watch } from 'vue'
import { useRouter } from 'vue-router'
import { api, request, session, clearSession, roles, canTeach, canAdmin, notify } from './api'
const router=useRouter()
const brand=reactive({ name:'鲸小有题', logo:'', description:'练习、考试与人工阅卷', color:'#1677ff' })
provide('brand',brand)
request('get','/settings').then(data=>Object.assign(brand,data)).catch(notify)
watch(brand,()=>{document.title=brand.name;document.documentElement.style.setProperty('--el-color-primary',brand.color)}, {deep:true,immediate:true})
watch(()=>session.user,(value)=>{if(!value && !router.currentRoute.value.meta.public)router.replace('/login')})
async function logout(){try{await api.get('/api/logout')}catch{}finally{clearSession();router.replace('/login')}}
</script>
