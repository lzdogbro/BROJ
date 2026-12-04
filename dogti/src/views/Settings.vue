<template><section class="settings"><div class="page-head"><div><h1>品牌设置</h1><p>仅超级管理员可修改，保存后立即应用。</p></div></div><el-card><el-form label-position="top" @submit.prevent="save"><el-form-item label="品牌名称"><el-input v-model="form.name" maxlength="60"/></el-form-item><el-form-item label="Logo（HTTPS 地址或本站图片路径）"><el-input v-model="form.logo" maxlength="1000"/></el-form-item><el-form-item label="站点介绍"><el-input v-model="form.description" type="textarea" maxlength="300"/></el-form-item><el-form-item label="主题颜色"><el-color-picker v-model="form.color"/></el-form-item><el-button type="primary" native-type="submit" :loading="saving">保存配置</el-button></el-form></el-card></section></template>
<script setup>
import { inject,reactive,ref } from 'vue'
import { ElMessage } from 'element-plus'
import { request,notify } from '../api'
const brand=inject('brand'),form=reactive({...brand}),saving=ref(false)
async function save(){saving.value=true;try{await request('put','/settings',form);Object.assign(brand,form);ElMessage.success('品牌配置已更新')}catch(e){notify(e)}finally{saving.value=false}}
</script>
