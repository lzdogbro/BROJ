import { readFileSync, readdirSync } from 'node:fs';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { join, relative } from 'node:path';
import { parse, babelParse } from '@vue/compiler-sfc';
import ECharts from 'vue-echarts';

const normalize = name => name.replace(/-/g, '').toLowerCase();
const camelize = name => name.replace(/-([a-z])/g, (_, letter) => letter.toUpperCase());
const supported = new Set(Object.keys((ECharts.default || ECharts).props));
const attributes = new Set(['class', 'style', 'id', 'ref', 'key', 'ref_key', 'ref_for']);

export function checkCharts(source, filename = 'component.vue') {
  const { descriptor, errors } = parse(source, { filename });
  if (errors.length) throw new Error(`${filename}: ${errors.join(', ')}`);
  const aliases = new Set(['echarts', 'vchart']);
  for (const script of [descriptor.script, descriptor.scriptSetup].filter(Boolean)) {
    const ast = babelParse(script.content, { sourceType: 'module', plugins: ['typescript', 'jsx'] });
    for (const node of ast.program.body) {
      if (node.type === 'ImportDeclaration' && node.source.value === 'vue-echarts') {
        for (const specifier of node.specifiers) {
          if (specifier.type === 'ImportDefaultSpecifier') aliases.add(normalize(specifier.local.name));
        }
      }
    }
  }
  const failures = [];
  let charts = 0;
  function visit(node) {
    if (node.type === 1 && aliases.has(normalize(node.tag))) {
      charts++;
      for (const prop of node.props) {
        const name = prop.type === 6 ? prop.name :
          prop.name === 'bind' && prop.arg?.isStatic ? prop.arg.content : null;
        if (!name || attributes.has(name) || /^(aria-|data-)/.test(name)) continue;
        if (!supported.has(camelize(name))) {
          const hint = name === 'options' ? 'option' : ['auto-resize', 'autoResize'].includes(name) ? 'autoresize' : null;
          failures.push(`${filename}:${prop.loc.start.line}: <${node.tag}> 不支持 ${name}${hint ? `，请使用 ${hint}` : ''}`);
        }
      }
    }
    for (const child of node.children || []) visit(child);
  }
  if (descriptor.template?.ast) visit(descriptor.template.ast);
  return { charts, failures };
}

function files(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap(entry => {
    const path = join(dir, entry.name);
    return entry.isDirectory() ? files(path) : path.endsWith('.vue') ? [path] : [];
  });
}
if (process.argv[1] && pathToFileURL(process.argv[1]).href === import.meta.url) {
  const root = fileURLToPath(new URL('../', import.meta.url));
  let charts = 0;
  const failures = [];
  for (const file of files(join(root, 'src'))) {
    const result = checkCharts(readFileSync(file, 'utf8'), relative(root, file));
    charts += result.charts; failures.push(...result.failures);
  }
  if (failures.length) {
    console.error(failures.join('\n')); process.exitCode = 1;
  } else console.log(`图表属性检查通过：${charts} 处图表，与已安装 vue-echarts 的 props 一致。`);
}
