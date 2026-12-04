import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { parse, babelParse } from '@vue/compiler-sfc';
import { reactive, watch, nextTick } from 'vue';
function option(file, section, name, api = {}) {
  const source = parse(readFileSync(new URL(file, import.meta.url), 'utf8')).descriptor.script.content;
  const component = babelParse(source, { sourceType: 'module' }).program.body.find(n => n.type === 'ExportDefaultDeclaration').declaration;
  const node = component.properties.find(n => n.key.name === section).value.properties.find(n => n.key.name === name);
  return new Function('api', 'utils', 'myMessage', 'mMessage', `return ({${source.slice(node.start, node.end)}}).${name}`)(api,
    { examplesToString: JSON.stringify }, { success() {} }, { success() {} });
}
for (const file of ['../src/views/admin/problem/Problem.vue', '../src/components/oj/group/Problem.vue']) {
  test(`${file}: initial language selection permits saving`, async () => {
    const calls = [];
    const save = dto => { calls.push(dto); return Promise.resolve({ data: { data: {} } }); };
    const state = reactive({
      problemLanguages: [], codeTemplate: {}, problemCodeTemplate: [],
      allLanguage: [{ id: 1, name: 'C', codeTemplate: 'int main() {}', contentType: 'text/x-csrc' }],
      problem: { problemId: 'TEST-1', title: 'Test', isRemote: false, judgeMode: 'default', isUploadCase: false, type: 0, examples: [], judgeCaseMode: 'default' },
      problemSamples: [{ input: '1', output: '1' }], problemTags: [], allTags: [],
      spjRecord: {}, error: {}, userInfo: { username: 'tester' },
      routeName: 'admin-create-problem', apiMethod: 'addGroupProblem', mode: 'add',
      group: { shortName: 'test' }, $route: { params: { groupID: 1 } },
      $router: { push() {} }, $emit() {}, $t: key => key,
    });
    const config = option(file, 'watch', 'problemLanguages');
    const handler = typeof config === 'function' ? config : config.handler;
    const stop = watch(() => state.problemLanguages, handler.bind(state), typeof config === 'function' ? {} : { deep: config.deep });
    try {
      // Creation selects defaults by mutating the array.
      state.problemLanguages.push('C');
      await nextTick();
      option(file, 'methods', 'submit', { admin_createProblem: save, addGroupProblem: save }).call(state);
      await nextTick();
      assert.equal(calls.length, 1);
      assert.equal(calls[0].languages[0].name, 'C');
      assert.deepEqual(calls[0].codeTemplates, []);
      assert.equal(state.codeTemplate.C.status, false);
    } finally { stop(); }
  });
}
