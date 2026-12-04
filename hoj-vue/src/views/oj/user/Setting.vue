<template>
  <el-card class="box-card">
    <el-collapse v-model="activeName" accordion>
      <el-collapse-item name="Account">
        <template #title>
          <i class="fa fa-gear"> {{ $t('m.Account_Setting') }}</i>
        </template>
        <component :is="Account"></component>
      </el-collapse-item>
      <el-collapse-item name="UserInfo">
        <template #title>
          <i class="fa fa-gear"> {{ $t('m.UserInfo_Setting') }}</i>
        </template>
        <component :is="UserInfo"></component>
      </el-collapse-item>
      <el-collapse-item name="ParentBinding">
        <template #title>
          <i class="fa fa-weixin"> {{ $t('m.Parent_Binding') }}</i>
        </template>
        <component :is="ParentBinding"></component>
      </el-collapse-item>
    </el-collapse>
  </el-card>
</template>
<script>
import Account from '@/components/oj/setting/Account';
import UserInfo from '@/components/oj/setting/UserInfo';
import ParentBinding from '@/components/oj/setting/ParentBinding';

export default {
  components: {
    Account,
    UserInfo,
    ParentBinding,
  },
  data() {
    return {
      Account: 'Account',
      UserInfo: 'UserInfo',
      ParentBinding: 'ParentBinding',
      activeName: 'Account',
    };
  },
};
</script>
<style scoped>
@media screen and (min-width: 1200px) {
  .box-card {
    margin-left: 10%;
    margin-right: 10%;
  }
}
:deep(.el-collapse-item__header){
  border-radius: 4px;
  font-size: 18px;
  color: #409eff;
}
</style>
