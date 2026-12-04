import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parse, babelParse } from '@vue/compiler-sfc';
import { ladderChartPoints, formatLadderScore, formatLadderChange } from '../src/common/pkScore.js';
const entry = (id, before, after) => ({ matchId: id, before, after, endTime: `2026-09-${String(id).padStart(2, '0')}T12:00:00` });
test('chart uses cumulative server ratings with a 2000 baseline and integer scores', () => {
  const entries = [entry(2, 2018, 1997), entry(1, 2000, 2018)];
  assert.deepEqual(ladderChartPoints(entries).map(r => r.after), [2000, 2018, 1997]);
  assert.equal(entries[0].matchId, 2);
  assert.deepEqual(ladderChartPoints([]), []);
  assert.equal(formatLadderScore(1997.123456), '1997');
  assert.equal(formatLadderChange(18), '+18');
  assert.equal(formatLadderChange(-14), '-14');
  assert.equal(formatLadderScore(null), '—');
});
function method(file, name, api) {
  const { descriptor } = parse(readFileSync(new URL(file, import.meta.url), 'utf8'));
  const source = descriptor.script.content;
  const component = babelParse(source, { sourceType: 'module' }).program.body.find(n => n.type === 'ExportDefaultDeclaration').declaration;
  const node = component.properties.find(n => n.key.name === 'methods').value.properties.find(n => n.key.name === name);
  return new Function('api', `return ({${source.slice(node.start, node.end)}}).${name}`)(api);
}
const chart = '../src/views/oj/pk/PkScoreChart.vue';
test('chart loads the ladder ledger without legacy history calculations', async () => {
  const entries = [entry(1, 2000, 2018)];
  const ctx = { requestVersion: 0, records: [] };
  await method(chart, 'load', { getLadderHistory: async () => ({ data: { data: entries } }) }).call(ctx);
  assert.deepEqual(ctx.records, entries);
  assert.equal(ctx.failed, false);
  assert.equal(ctx.loading, false);
});
test('failed ledger load clears loading; unmounted responses are ignored', async () => {
  const ctx = { requestVersion: 0, records: [] };
  await method(chart, 'load', { getLadderHistory: async () => { throw new Error('offline'); } }).call(ctx);
  assert.equal(ctx.failed, true);
  assert.equal(ctx.loading, false);
  let resolve;
  const pending = method(chart, 'load', { getLadderHistory: () => new Promise(r => { resolve = r; }) }).call(ctx);
  ctx.requestVersion++;
  resolve({ data: { data: [entry(1, 2000, 2018)] } });
  await pending;
  assert.deepEqual(ctx.records, []);
});
test('rank endpoints retain server ties across pages', async () => {
  for (const battle of [true, false]) {
    const calls = [];
    const ctx = { battle, limit: 30, keyword: 'user', requestVersion: 0 };
    await method('../src/views/oj/rank/DynamicRatingRank.vue', 'load', { getUnifiedRank: async (...args) => {
      calls.push(args);
      return { data: { data: { page: { records: [{ rank: 28, rating: 2000 }], total: 31 }, calculatedAt: '2026-09-25' } } };
    } }).call(ctx, 2);
    assert.deepEqual(calls[0], [battle ? 'battles' : 'problems', 2, 30, 'user']);
    assert.equal(ctx.rows[0].rank, 28);
    assert.equal(ctx.loading, false);
  }
});
