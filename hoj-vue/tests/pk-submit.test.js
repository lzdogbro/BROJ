import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parse, babelParse } from '@vue/compiler-sfc';

// Exercise the actual SFC methods without mounting the editor or contacting a judge.
function method(file, name, api, messages) {
  const { descriptor } = parse(readFileSync(new URL(file, import.meta.url), 'utf8'));
  const source = descriptor.script.content;
  const ast = babelParse(source, { sourceType: 'module' });
  const component = ast.program.body.find(node => node.type === 'ExportDefaultDeclaration').declaration;
  const methods = component.properties.find(node => node.key.name === 'methods').value;
  const node = methods.properties.find(node => node.key.name === name);
  return new Function('api', 'myMessage', 'JUDGE_STATUS_RESERVE',
    `return ({${source.slice(node.start, node.end)}}).${name}`)(api,
    { error: m => messages.push(m), warning: m => messages.push(m) }, { Pending: 9 });
}
const pk = '../src/views/oj/pk/PkPage.vue';
const editor = '../src/components/oj/common/CodeMirror.vue';
const context = () => ({ $t: key => key, pkStatus: 'running', isAuthenticated: true,
  isPkMode: true, submitDisabled: false, code: '', value: '', language: 'C++', mode: {} });

for (const [file, name, field] of [[pk, 'submitCode', 'code'], [editor, 'submitTestJudge', 'value']]) {
  test(`${name}: empty and oversized code show translated validation errors`, () => {
    const messages = [], run = method(file, name, {}, messages), ctx = context();
    run.call(ctx);
    ctx[field] = 'x'.repeat(65536);
    run.call(ctx);
    assert.deepEqual(messages, ['m.Code_can_not_be_empty', 'm.Code_Length_can_not_exceed_65535']);
  });
}

test('self-test shows loading immediately, blocks duplicates and recovers after rejection', async () => {
  let reject, calls = 0;
  const run = method(editor, 'submitTestJudge', { submitTestJudge: () => {
    calls++; return new Promise((_, r) => { reject = r; });
  } }, []);
  const ctx = { ...context(), value: 'int main() {}' };
  const pending = run.call(ctx);
  assert.equal(ctx.testJudgeLoding, true);
  assert.equal(ctx.testJudgeActiveTab, 'result');
  run.call(ctx);
  assert.equal(calls, 1);
  reject(new Error('network'));
  await pending;
  assert.equal(ctx.testJudgeLoding, false);
  assert.equal(ctx.testJudgeActiveTab, 'input');
});

test('PK submission failure clears waiting status and shows an error', async () => {
  const messages = [];
  const run = method(pk, 'submitCode', { submitCode: () => Promise.reject(new Error('network')) }, messages);
  const ctx = { ...context(), code: 'int main() {}' };
  await run.call(ctx);
  assert.equal(ctx.submitting, false);
  assert.equal(ctx.statusVisible, false);
  assert.deepEqual(messages, ['m.System_Error']);
});

test('PK submission without an ID does not leave a permanent pending result', async () => {
  const messages = [];
  const run = method(pk, 'submitCode', { submitCode: () => Promise.resolve({ data: { data: {} } }) }, messages);
  const ctx = { ...context(), code: 'int main() {}' };
  await run.call(ctx);
  assert.equal(ctx.statusVisible, false);
  assert.deepEqual(messages, ['m.System_Error']);
});

test('ended matches cannot submit through either action', () => {
  const ctx = { ...context(), pkStatus: 'ended', submitDisabled: true, code: 'x', value: 'x' };
  method(pk, 'submitCode', {}, []).call(ctx);
  method(editor, 'submitTestJudge', {}, []).call(ctx);
  assert.equal(ctx.submitting, undefined);
  assert.equal(ctx.testJudgeLoding, undefined);
});
