<template>
  <slot />
</template>
<script>
// 统一认证中心（Casdoor）对普通用户不可见：登录、注册、修改密码全部由 OJ 后端代理，
// 浏览器不跳转。此组件保留 props 只为兼容现有调用方，实际只负责透传插槽。
export default {
  props: { admin: Boolean, account: Boolean, inlineLogin: Boolean },
}
</script>
