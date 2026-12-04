<template><section><div class="page-head"><div><h1>用户管理</h1><p>设置鲸小有题角色与访问状态。账号身份沿用统一认证。</p></div></div><el-card><form class="filters" @submit.prevent="load"><el-input v-model="keyword" placeholder="按用户名搜索"/><el-button native-type="submit" type="primary">搜索</el-button></form><el-table :data="rows" v-loading="loading"><el-table-column prop="username" label="用户名"/><el-table-column label="角色"><template #default="{row}"><el-select v-model="row.role" :disabled="locked(row)"><el-option v-for="value in choices" :key="value" :value="value" :label="roles[value]"/></el-select></template></el-table-column><el-table-column label="停用"><template #default="{row}"><el-switch v-model="row.disabled" :disabled="locked(row)"/></template></el-table-column><el-table-column label="操作"><template #default="{row}"><el-button :disabled="locked(row)" :loading="saving===row.uid" @click="save(row)">保存</el-button></template></el-table-column></el-table></el-card></section></template>
<script setup>
import { ref,computed,onMounted } from 'vue'
import { ElMessageBox } from 'element-plus'
import { request,session,roles,notify } from '../api'
const rows=ref([]),keyword=ref(''),loading=ref(false),saving=ref(''),choices=computed(()=>session.user.role==='SUPER_ADMIN'?Object.keys(roles):['USER','TEACHER'])
const locked=row=>row.isRoot || row.uid===session.user.uid || (session.user.role!=='SUPER_ADMIN' && ['ADMIN','SUPER_ADMIN'].includes(row.originalRole))
async function load(){loading.value=true;try{rows.value=(await request('get','/users',null,{keyword:keyword.value})).map(r=>({...r,role:r.isRoot?'SUPER_ADMIN':r.role,originalRole:r.role,disabled:!!r.disabled}))}catch(e){notify(e)}finally{loading.value=false}}
async function save(row){try{await ElMessageBox.confirm(`确认修改 ${row.username} 的权限？`,'更新用户');saving.value=row.uid;await request('put','/users/'+row.uid,{role:row.role,disabled:row.disabled});await load()}catch(e){if(e instanceof Error)notify(e)}finally{saving.value=''}}
onMounted(load)
</script>
