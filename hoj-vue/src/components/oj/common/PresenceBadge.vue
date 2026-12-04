<template>
  <span v-if="status === 'online'" class="presence-badge online" :title="title" role="status">
    <span class="presence-dot" aria-hidden="true"></span>{{ $t('m.Presence_' + status) }}
  </span>
</template>
<script>
import { presence, subscribePresence } from '@/common/presence'
export default {
  name: 'PresenceBadge',
  props: { uid: String },
  data: () => ({ state: presence, unsubscribe: null }),
  computed: {
    status() { return this.state.statuses[this.uid] },
    title() { return this.$t(this.state.failed ? 'm.Presence_refresh_failed' : 'm.Presence_hint') },
  },
  watch: {
    uid: { immediate: true, handler(uid) { this.unsubscribe?.(); this.unsubscribe = subscribePresence(uid) } },
  },
  beforeUnmount() { this.unsubscribe?.() },
}
</script>
<style scoped>
.presence-badge { display: inline-flex; align-items: center; gap: 4px; font-size: 12px; margin: 0 5px; white-space: nowrap; color: #606266; }
.presence-dot { width: 7px; height: 7px; border-radius: 50%; background: #909399; }
.online .presence-dot { background: #32a852; }
.busy .presence-dot { background: #e34d59; }
.presence-error { color: #909399; }
</style>
