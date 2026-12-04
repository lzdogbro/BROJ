<template>
 <section><div class="page-head"><div><div class="eyebrow">QUESTION BANK</div><h1>{{ manage ? '题目管理' : '发现下一道好题' }}</h1><p>选择与判断，即时反馈；填空与简答，由教师批改。</p></div><el-button v-if="manage" type="primary" @click="edit()">新建题目</el-button></div>
 <el-card><form class="filters" @submit.prevent="load(1)"><el-input v-model="keyword" placeholder="搜索题目标题" clearable /><el-select v-model="type" placeholder="全部题型" clearable @change="load(1)"><el-option v-for="(name,value) in types" :key="value" :label="name" :value="value" /></el-select><el-button native-type="submit" type="primary">搜索</el-button></form>
 <el-alert v-if="error" :title="error" type="error" :closable="false" />
 <el-table :data="rows" v-loading="loading" empty-text="暂无题目"><el-table-column prop="id" label="编号" width="80"/><el-table-column prop="title" label="题目" min-width="220"/><el-table-column label="题型" width="105"><template #default="{row}"><el-tag>{{ types[row.type] }}</el-tag></template></el-table-column><el-table-column label="难度" width="80"><template #default="{row}">{{ difficulty[row.difficulty] }}</template></el-table-column><el-table-column prop="score" label="分值" width="75"/>
 <el-table-column v-if="manage" label="发布状态" width="90"><template #default="{row}">{{ row.published ? '已发布' : '草稿' }}</template></el-table-column>
 <el-table-column label="操作" width="160"><template #default="{row}"><template v-if="manage"><el-button link type="primary" @click="edit(row.id)">编辑</el-button><el-button link type="danger" @click="remove(row)">删除</el-button></template><el-button v-else link type="primary" :disabled="starting" @click="start(row.id)">开始答题 →</el-button></template></el-table-column></el-table>
 <el-pagination layout="prev, pager, next, total" :total="total" :page-size="20" v-model:current-page="page" @current-change="load" /></el-card>
 <el-dialog v-model="visible" :title="form.id ? '编辑题目' : '新建题目'" width="min(760px, 95vw)" destroy-on-close>
 <el-form label-position="top"><el-form-item label="标题"><el-input v-model="form.title" maxlength="200" /></el-form-item>
 <div class="form-row"><el-form-item label="题型"><el-select v-model="form.type" @change="form.answer=[]"><el-option v-for="(name,value) in types" :key="value" :label="name" :value="value"/></el-select></el-form-item><el-form-item label="难度"><el-select v-model="form.difficulty"><el-option v-for="(name,value) in difficulty" :key="value" :label="name" :value="value"/></el-select></el-form-item><el-form-item label="满分"><el-input-number v-model="form.score" :min="0.01" :max="1000" :precision="2" /></el-form-item></div>
 <el-form-item label="题干（支持多行文本与代码）"><el-input v-model="form.content" type="textarea" :rows="6" maxlength="50000" /></el-form-item>
 <template v-if="['SINGLE','MULTIPLE'].includes(form.type)"><el-form-item v-for="(_,i) in form.options" :key="i" :label="'选项 '+String.fromCharCode(65+i)"><el-input v-model="form.options[i]" /></el-form-item><el-button @click="form.options.push('')" :disabled="form.options.length>=10">添加选项</el-button><el-form-item label="正确答案"><el-select v-model="form.answer" multiple><el-option v-for="(_,i) in form.options" :key="i" :label="String.fromCharCode(65+i)" :value="String(i)" /></el-select></el-form-item></template>
 <el-form-item v-else-if="form.type==='JUDGE'" label="正确答案"><el-radio-group :model-value="form.answer[0]" @update:model-value="form.answer=[$event]"><el-radio value="true">正确</el-radio><el-radio value="false">错误</el-radio></el-radio-group></el-form-item>
 <el-form-item v-else label="参考答案（由教师人工评分）"><el-input :model-value="form.answer[0]||''" @update:model-value="form.answer=[$event]" type="textarea" :rows="3" /></el-form-item>
 <el-form-item label="解析"><el-input v-model="form.analysis" type="textarea" :rows="3" /></el-form-item><el-switch v-model="form.published" active-text="发布到题库" /></el-form>
 <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存题目</el-button></template></el-dialog></section>
</template>
<script setup>
import { ref,onMounted,computed } from 'vue'
import { useRoute,useRouter } from 'vue-router'
import { ElMessageBox,ElMessage } from 'element-plus'
import { request,types,notify } from '../api'
const route=useRoute(),router=useRouter(),manage=computed(()=>route.path.startsWith('/manage'))
const rows=ref([]),total=ref(0),page=ref(1),keyword=ref(''),type=ref(''),loading=ref(false),error=ref(''),visible=ref(false),form=ref({}),saving=ref(false),starting=ref(false)
const difficulty={EASY:'简单',MEDIUM:'中等',HARD:'困难'}
async function load(p=page.value){page.value=p;loading.value=true;error.value='';try{const data=await request('get','/questions',null,{page:p,keyword:keyword.value,type:type.value,manage:manage.value});rows.value=data.records;total.value=data.total}catch(e){error.value=e.message}finally{loading.value=false}}
onMounted(()=>load())
async function edit(id){try{form.value=id?await request('get',`/questions/${id}`,null,{manage:true}):{title:'',type:'SINGLE',difficulty:'EASY',content:'',options:['','','',''],answer:[],analysis:'',score:5,published:false};form.value.published=!!form.value.published;visible.value=true}catch(e){notify(e)}}
async function save(){saving.value=true;try{await request(form.value.id?'put':'post','/questions'+(form.value.id?'/'+form.value.id:''),form.value);visible.value=false;ElMessage.success('题目已保存');await load()}catch(e){notify(e)}finally{saving.value=false}}
async function remove(row){try{await ElMessageBox.confirm('删除题目后将从题库隐藏，已有答卷保留。','删除题目');await request('delete',`/questions/${row.id}`);await load()}catch(e){if(e instanceof Error)notify(e)}}
async function start(questionId){starting.value=true;try{const id=await request('post','/attempts',{questionId});await router.push('/attempts/'+id)}catch(e){notify(e)}finally{starting.value=false}}
</script>
