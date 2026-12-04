import test from 'node:test';
import assert from 'node:assert/strict';
import { checkCharts } from '../scripts/check-chart-props.js';

test('rejects legacy options and auto-resize with source locations', () => {
  const result = checkCharts('<template>\n<ECharts :options="data" auto-resize />\n</template>', 'rank.vue');
  assert.equal(result.failures.length, 2);
  assert.match(result.failures[0], /rank.vue:2:.*请使用 option/);
  assert.match(result.failures[1], /请使用 autoresize/);
});
test('accepts current chart props, kebab-case and ordinary attributes', () => {
  assert.deepEqual(checkCharts('<template><v-chart :option="data" autoresize :init-options="init" :loading-options="loading" ref="chart" style="height:260px" @click="click" /></template>').failures, []);
});
test('does not confuse CodeMirror and table options with chart props', () => {
  assert.deepEqual(checkCharts('<template><Codemirror :options="options" /><vxe-table auto-resize /></template>'), { charts: 0, failures: [] });
});
test('detects locally renamed chart imports', () => {
  const result = checkCharts('<script setup>import Graph from "vue-echarts";</script><template><Graph :options="data" /></template>');
  assert.equal(result.charts, 1);
  assert.equal(result.failures.length, 1);
});
