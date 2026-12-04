<template>
  <div>
    <!-- 首次进入的欢迎卡片 -->
    <transition name="guide-fade">
      <div v-if="guide.show && !guide.active" class="guide-card">
        <div class="guide-card-head">
          <span class="guide-emoji">👋</span>
          <span class="guide-title">欢迎来到菠萝 OJ</span>
        </div>
        <p class="guide-desc">
          花一分钟，跟着做你的第一道题。流程很简单：找题目 → 写代码 → 提交 → 看结果。
        </p>
        <div class="guide-actions">
          <el-button type="primary" size="small" round @click="start">开始新手引导</el-button>
          <el-button size="small" text @click="skip">跳过</el-button>
        </div>
      </div>
    </transition>

    <!-- 右下角常驻帮助图标（仅首页） -->
    <el-tooltip content="新手引导" placement="left" effect="dark">
      <div class="guide-help" @click="reopen">
        <el-icon><QuestionFilled /></el-icon>
      </div>
    </el-tooltip>
  </div>
</template>

<script>
import { QuestionFilled } from '@element-plus/icons-vue';
import {
  guide,
  loadGuideState,
  reopenGuide,
  finishGuide,
  startGuide,
} from '@/common/guide';

export default {
  name: 'GuideWelcome',
  components: { QuestionFilled },
  computed: {
    guide() {
      return guide;
    },
  },
  mounted() {
    loadGuideState();
  },
  methods: {
    start() {
      startGuide();
    },
    skip() {
      finishGuide();
    },
    reopen() {
      reopenGuide();
    },
  },
};
</script>

<style scoped>
.guide-card {
  position: fixed;
  top: 68px;
  left: 50%;
  transform: translateX(-50%);
  width: min(560px, 92vw);
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 8px 30px rgba(0, 0, 0, 0.18);
  border: 1px solid #e6f4ea;
  padding: 16px 20px 14px;
  z-index: 2200;
}
.guide-card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
}
.guide-emoji {
  font-size: 20px;
}
.guide-title {
  font-size: 16px;
  font-weight: 600;
  color: #2e7d32;
}
.guide-desc {
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 1.7;
  color: #555;
}
.guide-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.guide-help {
  position: fixed;
  right: 22px;
  bottom: 96px;
  width: 38px;
  height: 38px;
  border-radius: 50%;
  background: #2e7d32;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  cursor: pointer;
  box-shadow: 0 4px 14px rgba(46, 125, 50, 0.4);
  z-index: 2100;
  transition: transform 0.15s ease;
}
.guide-help:hover {
  transform: scale(1.08);
}
.guide-fade-enter-active,
.guide-fade-leave-active {
  transition: opacity 0.2s ease;
}
.guide-fade-enter-from,
.guide-fade-leave-to {
  opacity: 0;
}
</style>
