<template>
  <div>
    <el-tag
      class="filter-item"
      :effect="selected.length === 0 ? 'dark' : 'plain'"
      @click="$emit('clear')"
      >{{ $t('m.All') }}</el-tag
    >

    <!-- 一级：标签分类。点开二级菜单选具体标签，选完不自动关闭，方便连续多选。 -->
    <el-popover
      v-for="group in visibleGroups"
      :key="groupKey(group)"
      trigger="click"
      placement="bottom-start"
      :width="380"
      :show-arrow="false"
      popper-class="tag-filter-popper"
      @show="keyword = ''"
    >
      <template #reference>
        <el-tag
          class="filter-item tag-filter-group"
          :class="{ 'tag-filter-group--empty': isGroupEmpty(group) }"
          :effect="isGroupActive(group) ? 'dark' : 'plain'"
          >{{ groupLabel(group) }}</el-tag
        >
      </template>

      <div class="tag-filter-panel">
        <el-input
          v-model="keyword"
          :prefix-icon="$icons.Search"
          :placeholder="$t('m.Search_Filter_Tag')"
          size="small"
          clearable
        />
        <div v-if="filteredTags(group).length === 0" class="tag-filter-empty">
          {{ $t('m.No_Data') }}
        </div>
        <div v-else class="tag-filter-tags">
          <el-tag
            v-for="tag in filteredTags(group)"
            :key="tag.id"
            class="tag-filter-tag"
            :class="{ 'tag-filter-tag--empty': !tag.problemCount }"
            :effect="isSelected(tag) ? 'dark' : 'plain'"
            :color="isSelected(tag) ? tag.color || '#409eff' : ''"
            :style="tagStyle(tag)"
            @click="toggle(tag)"
            >{{ tag.name
            }}<span class="tag-filter-count">{{ tag.problemCount }}</span></el-tag
          >
        </div>
        <div class="tag-filter-footer">
          <span>{{ footerText }}</span>
          <el-button
            link
            type="primary"
            size="small"
            :disabled="selected.length === 0"
            @click="$emit('clear')"
            >{{ $t('m.Clean_All') }}</el-button
          >
        </div>
      </div>
    </el-popover>
  </div>
</template>

<script>
/**
 * 题目列表的「标签」筛选行：一级是标签分类，二级是该分类下的标签多选。
 *
 * 只负责展示与选择，不碰路由：选中变化通过 change 事件把标签对象数组交给父组件，
 * 由父组件写入 query.tagId（后端多标签是 AND 语义，选多个等于「需同时具备」）。
 *
 * 行外壳（<section> / <b class="problem-filter">）留在父组件里，
 * 以便和其他筛选行共用同一套 scoped 样式（字号、间距、baseline 对齐）。
 */
export default {
  name: 'TagFilterMenu',
  props: {
    // [{ classification: TagClassification|null, tagList: Tag[] }]
    groups: { type: Array, default: () => [] },
    // 已选标签对象数组（与父组件 filterTagList 同源，保证两侧栏同步）
    selected: { type: Array, default: () => [] },
    // 分类名渲染函数，复用父组件里带 [OJ] 前缀的逻辑
    nameOf: { type: Function, default: null },
    // 不在本菜单里展示的分类名（「难度」已由顶部的难度行承担）
    excludeNames: { type: Array, default: () => [] },
  },
  emits: ['change', 'clear'],
  data() {
    return { keyword: '' };
  },
  computed: {
    visibleGroups() {
      return (this.groups || []).filter(
        (g) =>
          (g.tagList || []).length > 0 &&
          !(
            g.classification &&
            this.excludeNames.includes(g.classification.name)
          )
      );
    },
    // 拼成一整串提交，避免模板里的换行被折成空格出现「标签 ，需同时满足」
    footerText() {
      const base = `${this.selected.length} · ${this.$t('m.Tags')}`;
      return this.selected.length > 1
        ? `${base}，${this.$t('m.Tags_Require_All')}`
        : base;
    },
  },
  methods: {
    groupKey(group) {
      return group.classification ? 'c' + group.classification.id : 'none';
    },
    groupLabel(group) {
      const base = this.nameOf
        ? this.nameOf(group.classification)
        : group.classification
        ? group.classification.name
        : this.$t('m.Unclassified');
      return base;
    },
    filteredTags(group) {
      const keyword = (this.keyword || '').trim().toLowerCase();
      const tags = group.tagList || [];
      if (!keyword) return tags;
      return tags.filter((tag) =>
        (tag.name || '').toLowerCase().includes(keyword)
      );
    },
    isSelected(tag) {
      return (this.selected || []).some((t) => String(t.id) === String(tag.id));
    },
    isGroupActive(group) {
      return (group.tagList || []).some((tag) => this.isSelected(tag));
    },
    // 未选中时用标签自身颜色染色（洛谷难度标签即靠颜色区分档位），选中时填充实色
    tagStyle(tag) {
      if (this.isSelected(tag)) return 'color:#fff';
      if (!tag.color) return '';
      return `color:${tag.color};border-color:${tag.color}`;
    },
    isGroupEmpty(group) {
      return (group.tagList || []).every((tag) => !tag.problemCount);
    },
    toggle(tag) {
      const selected = this.isSelected(tag);
      // 0 题的标签不可选；已经选中的仍允许取消，避免数据变动后卡住
      if (!selected && !tag.problemCount) return;
      const next = selected
        ? this.selected.filter((t) => String(t.id) !== String(tag.id))
        : [...this.selected, tag];
      this.$emit('change', next);
    },
  },
};
</script>

<style>
/* popover 内容被 teleport 到 body，scoped 样式不生效，这里用 popper-class 限定作用域 */
.tag-filter-popper.el-popover {
  padding: 10px;
}
.tag-filter-panel .tag-filter-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  max-height: 240px;
  overflow-y: auto;
  margin-top: 8px;
}
.tag-filter-panel .tag-filter-tag {
  cursor: pointer;
  max-width: 170px;
  overflow: hidden;
  text-overflow: ellipsis;
}
.tag-filter-panel .tag-filter-tag--empty {
  opacity: 0.45;
  cursor: not-allowed;
}
.tag-filter-panel .tag-filter-count {
  margin-left: 4px;
  font-size: 11px;
  opacity: 0.65;
}
.el-tag.tag-filter-group--empty {
  opacity: 0.55;
}
.tag-filter-panel .tag-filter-empty {
  padding: 16px 0;
  text-align: center;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.tag-filter-panel .tag-filter-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
