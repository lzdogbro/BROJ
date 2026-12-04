<template>
  <el-card shadow="always">
    <template #header>
      <div class="battle-heading">
        <span class="panel-title">{{ $t('m.Battle_Lobby') }}</span>
        <el-radio-group v-if="isAuthenticated" :model-value="state.preference" size="small" :disabled="state.saving" @change="changePresence">
          <el-radio-button value="online">{{ $t('m.Presence_online') }}</el-radio-button>
          <el-radio-button value="invisible">{{ $t('m.Presence_invisible') }}</el-radio-button>
        </el-radio-group>
      </div>
    </template>
    <el-empty v-if="!isAuthenticated" :description="$t('m.Battle_Login')">
      <el-button type="primary" @click="$store.dispatch('changeModalStatus', { visible: true, mode: 'Login' })">{{ $t('m.NavBar_Login') }}</el-button>
    </el-empty>
    <template v-else>
      <el-alert v-if="activityFailed" :title="$t('m.Presence_refresh_failed')" type="warning" :closable="false" class="battle-space" />
      <el-alert v-if="activeMatch" :title="$t('m.Battle_Active')" type="info" :closable="false" class="battle-space">
        <el-button type="primary" size="small" @click="enterMatch(activeMatch.id)">{{ $t('m.Battle_Return') }}</el-button>
      </el-alert>
      <el-alert v-else-if="state.preference === 'invisible'" :title="$t('m.Presence_switch_online')" type="info" :closable="false" class="battle-space" />
      <div v-if="liveInvites.length" class="battle-space">
        <h3>{{ $t('m.PK_Pending_Invites') }}</h3>
        <div v-for="invite in liveInvites" :key="invite.id" class="battle-invite">
          <div>
            <span>{{ invite.initiatorUid === userInfo.uid ? $t('m.Battle_Sent_To') : $t('m.PK_Invite_From') }} </span>
            <strong>{{ invite.initiatorUid === userInfo.uid ? (invite.opponentNickname || invite.opponentUsername) : (invite.initiatorNickname || invite.initiatorUsername) }}</strong>
            <span> · {{ invite.problemDisplayId }} {{ invite.problemTitle }} · {{ remaining(invite) }}s</span>
            <div>{{ $t('m.Battle_Rules') }}</div>
          </div>
          <div class="battle-actions">
            <el-button v-if="invite.initiatorUid === userInfo.uid" size="small" :loading="actionId === invite.id" @click="act(invite, 'cancel')">{{ $t('m.Cancel') }}</el-button>
            <template v-else>
              <el-button type="primary" size="small" :disabled="!!activeMatch || state.preference !== 'online'" :loading="actionId === invite.id" @click="act(invite, 'accept')">{{ $t('m.PK_Accept') }}</el-button>
              <el-button size="small" :loading="actionId === invite.id" @click="act(invite, 'reject')">{{ $t('m.PK_Reject') }}</el-button>
            </template>
          </div>
        </div>
      </div>
      <PkScoreChart :key="userInfo.uid" :uid="userInfo.uid" />
      <el-tabs :model-value="tab" @update:model-value="changeTab">
        <el-tab-pane :label="$t('m.Battle_Lobby')" name="lobby">
          <div class="battle-filters">
            <el-input v-model="keyword" clearable :placeholder="$t('m.PK_Search_Placeholder')" @keyup.enter="search" @clear="search" />
            <el-button type="primary" :loading="loading" @click="search">{{ $t('m.Battle_Search') }}</el-button>
            <el-checkbox v-model="onlineOnly" @change="search">{{ $t('m.Battle_Online_Only') }}</el-checkbox>
          </div>
          <el-alert v-if="usersFailed" :title="$t('m.Presence_refresh_failed')" type="warning" :closable="false" />
          <el-table :data="users" v-loading="loading" row-key="uid" :empty-text="$t('m.Battle_No_Opponents')">
            <el-table-column :label="$t('m.User')" min-width="110">
              <template #default="{ row }"><div class="battle-user">
                <Avatar :username="row.username" :src="row.avatar" :gender="row.gender" :size="30" :inline="true" />
                <router-link :to="{ name: 'UserHome', query: { uid: row.uid } }">{{ row.nickname || row.username }}</router-link>
              </div></template>
            </el-table-column>
            <el-table-column :label="$t('m.Ladder_Score')" width="110"><template #default="{ row }">{{ formatScore(row.ladderScore) }}</template></el-table-column>
            <el-table-column :label="$t('m.Status')" width="75"><template #default="{ row }"><PresenceBadge :uid="row.uid" /></template></el-table-column>
            <el-table-column :label="$t('m.Battle_Action')" width="110" fixed="right"><template #default="{ row }">
              <el-button type="primary" size="small" :disabled="!canInvite(row)" @click="invite(row)">{{ $t('m.Battle_Invite') }}</el-button>
            </template></el-table-column>
          </el-table>
          <Pagination :total="total" :current="page" :page-size="20" @on-change="changePage" />
        </el-tab-pane>
        <el-tab-pane :label="$t('m.Battle_History')" name="history" lazy>
          <PkHistory :key="userInfo.uid" embedded />
        </el-tab-pane>
      </el-tabs>
      <PkInviteDialog v-model="dialogVisible" :opponent="selectedUser" @sent="loadActivity" />
    </template>
  </el-card>
</template>
<script>
import { mapGetters } from 'vuex'
import api from '@/common/api'
import { presence, setPresencePreference } from '@/common/presence'
import Avatar from '@/components/common/Avatar.vue'
import PresenceBadge from '@/components/oj/common/PresenceBadge.vue'
import PkInviteDialog from '@/components/oj/common/PkInviteDialog.vue'
import Pagination from '@/components/oj/common/Pagination.vue'
import PkHistory from './PkHistory.vue'
import PkScoreChart from './PkScoreChart.vue'
import { formatLadderScore } from '@/common/pkScore'
export default {
  name: 'PkLobby', components: { Avatar, PresenceBadge, PkInviteDialog, Pagination, PkHistory, PkScoreChart },
  data: () => ({ state: presence, keyword: '', onlineOnly: true, page: 1, total: 0, users: [], invites: [], activeMatch: null,
    loading: false, usersFailed: false, activityFailed: false, dialogVisible: false, selectedUser: null,
    actionId: null, now: Date.now(), pollTimer: null, clockTimer: null, requestVersion: 0, activityPending: false }),
  computed: {
    ...mapGetters(['isAuthenticated', 'userInfo']),
    tab() { return this.$route.query.tab === 'history' ? 'history' : 'lobby' },
    liveInvites() { return this.invites.filter(invite => this.remaining(invite) > 0) },
  },
  watch: { isAuthenticated() { this.requestVersion++; this.users = []; this.invites = []; this.activeMatch = null; this.refresh() } },
  mounted() {
    this.refresh()
    if (this.isAuthenticated && this.tab === 'history') this.loadUsers(false)
    this.pollTimer = setInterval(this.refresh, 15000)
    this.clockTimer = setInterval(() => { this.now = Date.now() }, 1000)
    document.addEventListener('visibilitychange', this.refresh)
  },
  beforeUnmount() {
    this.requestVersion++
    clearInterval(this.pollTimer); clearInterval(this.clockTimer)
    document.removeEventListener('visibilitychange', this.refresh)
  },
  methods: {
    formatScore: formatLadderScore,
    remaining(invite) { const expires = new Date(invite.expiresAt).getTime(); return Number.isFinite(expires) ? Math.max(0, Math.min(60, Math.ceil((expires - this.now) / 1000))) : 0 },
    changeTab(tab) { this.$router.replace({ query: { ...this.$route.query, tab } }) },
    changePresence(value) { setPresencePreference(value).then(this.loadActivity).catch(() => {}) },
    canInvite(row) { return !this.usersFailed && !this.activityFailed && !this.state.failed && !this.activeMatch && !this.state.inPk && this.state.preference === 'online' && this.state.statuses[row.uid] === 'online' },
    invite(row) { if (this.canInvite(row)) { this.selectedUser = row; this.dialogVisible = true } },
    enterMatch(id) { this.$router.push({ name: 'PkPage', params: { matchId: id } }) },
    search() { this.page = 1; this.loadUsers(true) },
    changePage(page) { this.page = page; this.loadUsers(true) },
    refresh() { if (!this.isAuthenticated || document.hidden) return; this.loadActivity(); if (this.tab === 'lobby') this.loadUsers(false) },
    async loadUsers(showLoading) {
      if (!this.isAuthenticated) return
      const version = ++this.requestVersion
      if (showLoading) this.loading = true
      try {
        const { data } = await api.getPkLobbyUsers({ keyword: this.keyword, onlineOnly: this.onlineOnly, currentPage: this.page, limit: 20 })
        if (version !== this.requestVersion) return
        this.users = data.data.records || []; this.total = data.data.total
        this.users.forEach(user => { this.state.statuses[user.uid] = user.presence })
        this.usersFailed = false
      } catch { if (version === this.requestVersion) this.usersFailed = true }
      finally { if (version === this.requestVersion) this.loading = false }
    },
    async loadActivity() {
      if (!this.isAuthenticated || this.activityPending) return
      const uid = this.userInfo.uid
      this.activityPending = true
      try {
        const [active, invites] = await Promise.all([api.getMyActivePkMatch(), api.getMyAllPkInvites()])
        if (!this.isAuthenticated || this.userInfo.uid !== uid) return
        this.activeMatch = active.data.data; this.invites = invites.data.data || []
        this.state.inPk = !!this.activeMatch; this.activityFailed = false
      } catch { this.activityFailed = true } finally { this.activityPending = false }
    },
    async act(invite, action) {
      if (this.actionId !== null) return
      this.actionId = invite.id
      try {
        if (action === 'cancel') await api.cancelPkInvite({ matchId: invite.id })
        else await api.respondPkInvite({ matchId: invite.id, accept: action === 'accept' })
        if (action === 'accept') this.enterMatch(invite.id)
      } catch {} finally { this.actionId = null; this.loadActivity() }
    },
  },
}
</script>
<style scoped>
.battle-heading, .battle-filters, .battle-invite, .battle-actions, .battle-user { display: flex; align-items: center; gap: 12px; }
.battle-heading, .battle-invite { justify-content: space-between; flex-wrap: wrap; }
.battle-filters { flex-wrap: wrap; margin-bottom: 16px; }
.battle-filters .el-input { width: 260px; max-width: 100%; }
.battle-space { margin-bottom: 16px; }
.battle-invite { padding: 12px 0; border-bottom: 1px solid var(--el-border-color-lighter); }
.battle-user { min-width: 0; }
.battle-user a { overflow-wrap: anywhere; }
.battle-actions { flex-shrink: 0; }
</style>
