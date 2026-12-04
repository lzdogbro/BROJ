<template>
  <el-dialog :model-value="modelValue" :title="$t('m.PK_Invite_Title')" width="min(480px, calc(100vw - 24px))"
    :close-on-click-modal="!sending" @update:model-value="$emit('update:modelValue', $event)">
    <el-alert v-if="state.preference === 'invisible'" :title="$t('m.Presence_switch_online')" type="info" :closable="false" />
    <el-form label-position="top">
      <el-form-item :label="$t('m.PK_Search_User')">
        <el-autocomplete v-if="!opponent" v-model="userSearch" :fetch-suggestions="searchUsers"
          :placeholder="$t('m.PK_Search_Placeholder')" @input="selectedUser = null" @select="selectedUser = $event" style="width:100%">
          <template #default="{ item }">{{ item.nickname || item.username }} · {{ item.username }} <PresenceBadge :uid="item.uid" /></template>
        </el-autocomplete>
        <span v-if="selectedUser">{{ selectedUser.nickname || selectedUser.username }} <PresenceBadge :uid="selectedUser.uid" /></span>
      </el-form-item>
      <el-form-item :label="$t('m.Battle_Selection')">
        <el-radio-group v-model="selection">
          <el-radio value="random">{{ $t('m.Battle_Random') }}</el-radio>
          <el-radio value="custom">{{ $t('m.Battle_Custom') }}</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item v-if="selection === 'custom'" :label="$t('m.Problem')">
        <el-select v-model="selectedProblem" filterable remote :remote-method="searchProblems" :loading="problemLoading"
          :placeholder="$t('m.Battle_Search_Problem')" style="width:100%">
          <el-option v-for="item in problems" :key="item.problemId" :value="item.problemId" :label="`${item.problemId} · ${item.title}`" />
        </el-select>
      </el-form-item>
      <el-alert :title="$t('m.Battle_Rules')" type="info" :closable="false" />
      <p>{{ $t('m.Ladder_Rules') }}</p>
      <p v-if="selection === 'random'">{{ $t('m.Battle_Random_Hint') }}</p>
    </el-form>
    <template #footer>
      <el-button @click="$emit('update:modelValue', false)" :disabled="sending">{{ $t('m.Cancel') }}</el-button>
      <el-button type="primary" :disabled="!canSend" :loading="sending" @click="send">{{ $t('m.PK_Invite_Send') }}</el-button>
    </template>
  </el-dialog>
</template>
<script>
import api from '@/common/api'
import PresenceBadge from './PresenceBadge.vue'
import { presence } from '@/common/presence'
export default {
  name: 'PkInviteDialog', components: { PresenceBadge },
  props: { modelValue: Boolean, opponent: Object, problemId: String, problemTitle: String },
  emits: ['update:modelValue', 'sent'],
  data: () => ({ state: presence, selectedUser: null, userSearch: '', selection: 'random', selectedProblem: '', problems: [], sending: false, problemLoading: false, searchVersion: 0 }),
  computed: {
    canSend() { return this.selectedUser && this.state.preference === 'online' && !this.state.inPk && !this.state.failed &&
      this.state.statuses[this.selectedUser.uid] === 'online' && (this.selection === 'random' || !!this.selectedProblem) },
  },
  watch: { modelValue(open) {
    if (!open) { this.searchVersion++; return }
    this.selectedUser = this.opponent || null
    this.userSearch = ''
    this.selection = this.problemId ? 'custom' : 'random'
    this.selectedProblem = this.problemId || ''
    this.problems = this.problemId ? [{ problemId: this.problemId, title: this.problemTitle || this.problemId }] : []
    this.searchProblems('')
  } },
  methods: {
    searchUsers(keyword, callback) {
      api.getPkLobbyUsers({ keyword, onlineOnly: true, limit: 10, currentPage: 1 }).then(res => {
        const records = res.data.data.records || []
        records.forEach(user => { this.state.statuses[user.uid] = user.presence; user.value = user.nickname || user.username })
        callback(records)
      }).catch(() => callback([]))
    },
    async searchProblems(keyword) {
      const version = ++this.searchVersion
      this.problemLoading = true
      try {
        const { data } = await api.getPkProblems(keyword)
        if (version !== this.searchVersion) return
        const selected = this.problems.find(p => p.problemId === this.selectedProblem)
        this.problems = data.data || []
        if (selected && !this.problems.some(p => p.problemId === selected.problemId)) this.problems.unshift(selected)
      } catch {} finally { if (version === this.searchVersion) this.problemLoading = false }
    },
    async send() {
      if (!this.canSend || this.sending) return
      this.sending = true
      try {
        const { data } = await api.sendPkInvite({ opponentUid: this.selectedUser.uid, selection: this.selection,
          problemId: this.selection === 'custom' ? this.selectedProblem : undefined })
        this.$emit('update:modelValue', false)
        this.$emit('sent', data.data)
        this.$msg.success(this.$t('m.PK_Invite_Sent'))
      } catch {} finally { this.sending = false }
    },
  },
}
</script>
