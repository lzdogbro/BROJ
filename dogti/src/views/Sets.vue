<template>
 <section><div class="page-head"><div><div class="eyebrow">LEARNING PATHS</div><h1>{{ manage ? '题单与任务管理' : '题单与学习任务' }}</h1><p>公开题单自由练习，教师布置的任务会出现在这里。</p></div><el-button v-if="manage" type="primary" @click="edit()">创建题单 / 任务</el-button></div>
 <el-alert v-if="error" :title="error" type="error" :closable="false" />
 <div v-loading="loading" class="set-grid"><el-card v-for="row in rows" :key="row.id" class="set-card"><el-tag>{{ kinds[row.kind] }}</el-tag><h2>{{ row.title }}</h2><p>{{ row.description || '开始一段新的练习' }}</p><div class="meta">截止：{{ formatTime(row.ends_at) }}</div><div class="meta" v-if="row.duration_minutes">限时 {{ row.duration_minutes }} 分钟</div><div class="card-actions"><el-button type="primary" plain @click="detail(row.id)">查看题目</el-button><template v-if="manage"><el-button @click="edit(row.id)">编辑</el-button><el-button link type="danger" @click="remove(row)">删除</el-button></template><el-button v-else :disabled="starting" @click="start(row.id)">开始 / 继续</el-button></div></el-card></div>
 <el-empty v-if="!loading && !rows.length && !error" description="暂无题单或任务" />
 <el-dialog v-model="detailVisible" :title="selected.title" width="min(700px,95vw)"><p>{{ selected.description }}</p><el-table :data="selected.questions"><el-table-column prop="title" label="题目"/><el-table-column label="题型"><template #default="{row}">{{ types[row.type] }}</template></el-table-column><el-table-column prop="score" label="分值"/></el-table><template #footer><el-button @click="detailVisible=false">关闭</el-button></template></el-dialog>
 <el-dialog v-model="visible" title="编辑题单与任务" width="min(820px,95vw)" destroy-on-close><el-form label-position="top">
 <el-form-item label="名称"><el-input v-model="form.title" maxlength="200"/></el-form-item><el-form-item label="说明"><el-input v-model="form.description" type="textarea" /></el-form-item>
 <el-form-item label="类型"><el-radio-group v-model="form.kind"><el-radio value="LIST">公开题单</el-radio><el-radio value="PRACTICE">指定用户练习</el-radio><el-radio v-if="canAdmin()" value="EXAM">考试</el-radio></el-radio-group></el-form-item>
 <div class="form-row"><el-form-item label="开始时间"><el-date-picker v-model="form.startsAt" type="datetime" /></el-form-item><el-form-item label="截止时间"><el-date-picker v-model="form.endsAt" type="datetime" /></el-form-item></div>
 <el-form-item label="答题时长（分钟；0 表示不限时）"><el-input-number v-model="form.durationMinutes" :min="0" :max="1440" /></el-form-item>
 <el-form-item v-if="form.kind!=='LIST'" label="参与用户（用户名，每行一个或用逗号分隔）"><el-input v-model="names" type="textarea" :rows="3" /></el-form-item>
 <el-form-item label="已选题目"><div class="selected-tags"><el-tag v-for="q in chosen" :key="q.id" closable @close="chosen=chosen.filter(x=>x.id!==q.id)">#{{q.id}} {{q.title}}</el-tag></div></el-form-item>
 <div class="filters"><el-input v-model="search" placeholder="搜索自己或公开的题目" @keyup.enter="findQuestions" /><el-switch v-model="mine" active-text="我的题目" @change="findQuestions"/><el-button @click="findQuestions">搜索</el-button></div>
 <el-table :data="candidates" size="small"><el-table-column prop="id" label="编号" width="70"/><el-table-column prop="title" label="题目"/><el-table-column label="操作" width="90"><template #default="{row}"><el-button link :disabled="chosen.some(q=>q.id===row.id)" @click="chosen.push(row)">添加</el-button></template></el-table-column></el-table>
 <el-pagination layout="prev,pager,next" :total="candidateTotal" :page-size="20" v-model:current-page="candidatePage" @current-change="findQuestions"/>
 <el-switch v-model="form.published" active-text="发布（发布后学生可见）" /></el-form>
 <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template></el-dialog></section>
</template>
<script setup>
import { ref,computed,onMounted } from 'vue'
import { useRoute,useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { request,kinds,types,formatTime,canAdmin,notify } from '../api'
const route=useRoute(),router=useRouter(),manage=computed(()=>route.path.startsWith('/manage'))
const rows=ref([]),loading=ref(false),error=ref(''),visible=ref(false),detailVisible=ref(false),selected=ref({}),form=ref({}),names=ref(''),chosen=ref([]),candidates=ref([]),search=ref(''),mine=ref(true),saving=ref(false),starting=ref(false),candidatePage=ref(1),candidateTotal=ref(0)
async function load(){loading.value=true;try{rows.value=await request('get','/sets',null,{manage:manage.value})}catch(e){error.value=e.message}finally{loading.value=false}}
onMounted(load)
async function findQuestions(){try{const r=await request('get','/questions',null,{manage:mine.value,keyword:search.value,page:candidatePage.value});candidates.value=r.records;candidateTotal.value=r.total}catch(e){notify(e)}}
async function detail(id){try{selected.value=await request('get',`/sets/${id}`,null,{manage:manage.value});detailVisible.value=true}catch(e){notify(e)}}
async function edit(id){try{const r=id?await request('get',`/sets/${id}`,null,{manage:true}):{};form.value={id,title:r.title||'',description:r.description||'',kind:r.kind||'LIST',durationMinutes:r.duration_minutes||0,startsAt:r.starts_at?new Date(r.starts_at):null,endsAt:r.ends_at?new Date(r.ends_at):null,published:!!r.published};names.value=(r.usernames||[]).join('\n');chosen.value=r.questions||[];visible.value=true;await findQuestions()}catch(e){notify(e)}}
async function save(){saving.value=true;try{const b={...form.value,questionIds:chosen.value.map(q=>q.id),usernames:names.value.split(/[\n,，]+/).map(s=>s.trim()).filter(Boolean),startsAt:form.value.startsAt?new Date(form.value.startsAt).toISOString():null,endsAt:form.value.endsAt?new Date(form.value.endsAt).toISOString():null};await request(b.id?'put':'post','/sets'+(b.id?'/'+b.id:''),b);visible.value=false;await load()}catch(e){notify(e)}finally{saving.value=false}}
async function remove(row){try{await ElMessageBox.confirm('隐藏题单并停止新答题，已生成答卷保留。','删除题单');await request('delete','/sets/'+row.id);await load()}catch(e){if(e instanceof Error)notify(e)}}
async function start(setId){starting.value=true;try{const id=await request('post','/attempts',{setId});await router.push('/attempts/'+id)}catch(e){notify(e)}finally{starting.value=false}}
</script>
