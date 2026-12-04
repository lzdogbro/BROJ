<template>
  <div class="accordion">
    <header>
      <span class="title">{{ title }}</span>
      <span class="header_right">
        <slot name="header"></slot>
      </span>
    </header>
    <div class="body" v-show="isOpen">
      <slot></slot>
    </div>
    <footer @click="changeVisible">
      <el-icon
        :class="{ rotate: !isOpen }"
        style="color:#2d8cf0"
      ><CaretTop /></el-icon>
    </footer>
  </div>
</template>

<script>
import { CaretTop } from '@element-plus/icons-vue';
export default {
  name: 'Accordion',
  components: { CaretTop },
  emits: ['changeVisible'],
  props: {
    title: {
      type: String,
      required: true,
    },
    isOpen: {
      type: Boolean,
      required: false,
      default: true,
    },
    index: {
      type: Number,
      required: false,
    },
  },
  methods: {
    changeVisible() {
      this.$emit('changeVisible', this.index, !this.isOpen);
    },
  },
};
</script>

<style scoped>
.accordion {
  width: 100%;
  min-width: 0;
  box-shadow: 0 1px 2px 0 rgb(34 36 38 / 15%), 0 0 0 1px rgb(34 36 38 / 15%);
}
.accordion header {
  position: relative;
}
.title {
  font-size: 16px;
  margin: 0 0 0 10px;
  line-height: 50px;
  font-weight: bolder;
}
.header_right {
  float: right;
}

.body {
  background-color: #f9fafc;
  border-top: 1px solid rgb(34 36 38 / 15%);
  clear: both;
  overflow: hidden;
  padding: 15px 10px;
}
footer {
  border-top: 1px solid rgb(34 36 38 / 15%);
  height: 36px;
  box-sizing: border-box;
  background-color: #fff;
  border-bottom-left-radius: 4px;
  border-bottom-right-radius: 4px;
  text-align: center;
  margin-top: -1px;
  color: #d3dce6;
  cursor: pointer;
  transition: 0.2s;
}
footer:hover {
  background-color: #ebeef5;
}
.rotate {
  transform: rotate(180deg);
}
</style>
