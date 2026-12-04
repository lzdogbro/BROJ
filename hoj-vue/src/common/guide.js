import { reactive } from 'vue';
import confetti from 'canvas-confetti';
import api from '@/common/api';

const STEP_KEY = 'broj_guide_step';

/** 新手指引共 7 步 */
const GUIDE_TOTAL = 6;

/**
 * 步骤定义：
 *   1 首页导航「练习」
 *   2 题库题目列表
 *   3 题目页代码编辑器
 *   4 「在线自测」按钮
 *   5 自测抽屉里的用例输入
 *   6 自测抽屉里的「运行」按钮
 *   7 「提交」按钮
 */
const STEPS = {
  1: {
    target: '[data-guide="practice"], #header',
    title: '第 1 步 · 浏览题目',
    desc: '点「练习」菜单里的「题目」就能浏览所有题目。',
    placement: 'bottom',
  },
  2: {
    target: '#guide-problem-list',
    title: '第 2 步 · 挑选题目',
    desc: '这里能按难度和标签筛选。强烈建议从 hello2027 开始。',
    placement: 'bottom',
  },
  3: {
    target: '#submit-code',
    title: '第 3 步 · 写代码',
    desc: '选好语言后，开始写代码，写好后点击「在线自测」。',
    placement: 'left',
  },
  4: {
    target: '.test-judge-drawer',
    title: '第 4 步 · 填入用例',
    desc: '点击「填充用例1」快速填入，或自己写也可以。',
    placement: 'left',
  },
  5: {
    target: '#guide-run-btn',
    title: '第 5 步 · 运行自测',
    desc: '点这里运行，看输出对不对。',
    placement: 'left',
  },
  6: {
    target: '#guide-submit-btn',
    title: '第 6 步 · 提交代码',
    desc: '自测没问题就点提交。绿色的Accepted就是通过，快去欣赏你的烟花吧！',
    placement: 'left',
  },
};

export const guide = reactive({ show: false, active: false, step: 0 });

let maskEl = null;
let cardEl = null;
let routerRef = null;
let started = false;
let drawerTimer = null;

/* ---------------- 状态 ---------------- */

export function getStep() {
  return Number(sessionStorage.getItem(STEP_KEY) || 0);
}

export function setStep(step) {
  guide.step = step;
  if (step > 0 && step < 99) {
    sessionStorage.setItem(STEP_KEY, String(step));
  } else {
    sessionStorage.removeItem(STEP_KEY);
  }
}

export async function loadGuideState() {
  try {
    const res = await api.getGuideState();
    guide.show = !!(res && res.data && res.data.data && res.data.data.show);
  } catch (e) {
    guide.show = false;
  }
}

export async function finishGuide() {
  sessionStorage.removeItem(STEP_KEY);
  guide.active = false;
  guide.show = false;
  guide.step = 99;
  destroyOverlay();
  try {
    await api.skipGuide();
  } catch (e) {
    /* 网络失败不阻断关闭 */
  }
}

export function reopenGuide() {
  guide.active = false;
  guide.show = true;
}

/* ---------------- 遮罩与卡片 ---------------- */

function destroyOverlay() {
  if (maskEl && maskEl.parentNode) maskEl.parentNode.removeChild(maskEl);
  if (cardEl && cardEl.parentNode) cardEl.parentNode.removeChild(cardEl);
  maskEl = null;
  cardEl = null;
}

function unionRect(rects) {
  const list = rects.filter(Boolean);
  if (!list.length) return null;
  const left = Math.min(...list.map((r) => r.left));
  const top = Math.min(...list.map((r) => r.top));
  const right = Math.max(...list.map((r) => r.right));
  const bottom = Math.max(...list.map((r) => r.bottom));
  return { left, top, width: right - left, height: bottom - top };
}

function getTargetRect(step) {
  if (step === 4) {
    // 自测抽屉 + 下方提交面板一起挖出来：
    // 上边是「测试用例 / 运行结果 / 运行自测」标签，下边是提交评测等按钮
    const drawer = document.querySelector('.test-judge-drawer');
    const panel = document.querySelector('#submit-code');
    const union = unionRect([
      drawer && drawer.getBoundingClientRect(),
      panel && panel.getBoundingClientRect(),
    ]);
    if (union) return union;
    if (drawer) return drawer.getBoundingClientRect();
  }
  if (step === 1) {
    // 第 1 步：把「练习」和展开后的下拉菜单一起圈进挖洞区域
    const practice = document.querySelector('[data-guide="practice"]');
    const popup = document.querySelector('.el-menu--popup');
    const union = unionRect([
      practice && practice.getBoundingClientRect(),
      popup && popup.getBoundingClientRect(),
    ]);
    if (union) return union;
    if (practice) return practice.getBoundingClientRect();
    const header = document.querySelector('#header');
    return header ? header.getBoundingClientRect() : null;
  }
  const el = document.querySelector(STEPS[step] && STEPS[step].target);
  return el ? el.getBoundingClientRect() : null;
}

/** 遮罩挖洞 + 提示卡；遮罩 pointer-events:none，页面任意位置都能点。 */
function renderStep(step) {
  if (!guide.active) return;
  const def = STEPS[step];
  if (!def) return;
  // 第 1 步要先展开「练习」菜单，等菜单渲染完再取合并区域
  if (step === 1) {
    if (typeof window.__brojGuideOpenPractice === 'function') {
      window.__brojGuideOpenPractice();
    }
    setTimeout(() => {
      if (guide.active && guide.step === 1) drawStep(step);
    }, 420);
    return;
  }
  drawStep(step);
}

function drawStep(step) {
  // 防止过期绘制：第 1 步的延迟回调可能在已经跳到题库页之后才执行，
  // 那时 step 已变成 2，必须丢弃，否则会在题库页画第 1 步的遮罩。
  if (!guide.active || guide.step !== step) return;
  const def = STEPS[step];
  if (!def) return;

  // 只有目标完全在视口外才滚动过去；部分露出的长列表不能滚动，
  // 否则「滚过去→仍然超出一半→再滚」会无限重试，第 2 步永远画不出来。
  if (step !== 1) {
    const target = document.querySelector(def.target);
    if (target) {
      const tr = target.getBoundingClientRect();
      if (tr.bottom < 0 || tr.top > window.innerHeight) {
        target.scrollIntoView({ block: 'center', behavior: 'auto' });
        setTimeout(() => drawStep(step), 150);
        return;
      }
    }
  }

  const r = getTargetRect(step);
  if (!r || (r.width === 0 && r.height === 0)) return;

  destroyOverlay();

  // 挖洞遮罩：目标区域保持原亮度，其余变暗；不拦截任何点击
  maskEl = document.createElement('div');
  maskEl.className = 'broj-guide-mask';
  maskEl.style.cssText =
    'position:fixed;pointer-events:none;z-index:2147483000;border-radius:8px;' +
    'left:' + (r.left - 6) + 'px;top:' + (r.top - 6) + 'px;' +
    'width:' + (r.width + 12) + 'px;height:' + (r.height + 12) + 'px;' +
    'box-shadow:0 0 0 9999px rgba(0,0,0,.45);';
  document.body.appendChild(maskEl);

  // 提示卡
  cardEl = document.createElement('div');
  cardEl.className = 'broj-guide-card';
  const prevDisabled = step <= 1;
  cardEl.innerHTML =
    '<div class="broj-guide-card-title">' + def.title + '（' + step + ' / ' + GUIDE_TOTAL + '）</div>' +
    '<div class="broj-guide-card-desc">' + def.desc + '</div>' +
    '<div class="broj-guide-card-actions">' +
    '<button type="button" class="broj-guide-prev"' + (prevDisabled ? ' disabled' : '') + '>上一步</button>' +
    '<button type="button" class="broj-guide-skip">跳过引导</button>' +
    '</div>';
  document.body.appendChild(cardEl);

  // 卡片位置：第 1 步固定右下角（目标在左上角，放下面会挡住下拉菜单）；
  // 其余步骤放目标下方，空间不够翻到上方。
  if (step === 1) {
    cardEl.style.right = '24px';
    cardEl.style.bottom = '96px';
  } else if (def.placement === 'left') {
    // 第 3 步起统一放高亮区域左侧的题目描述区，垂直对齐编辑器顶部，
    // 避免挡住编辑器顶部的语言选择栏
    const cardRect = cardEl.getBoundingClientRect();
    const editor = document.querySelector('#guide-editor');
    const anchor = editor ? editor.getBoundingClientRect() : r;
    let left = anchor.left - cardRect.width - 16;
    left = Math.max(12, left);
    let top = Math.max(12, anchor.top);
    top = Math.min(top, Math.max(12, window.innerHeight - cardRect.height - 12));
    cardEl.style.top = top + 'px';
    cardEl.style.left = left + 'px';
  } else {
    const cardRect = cardEl.getBoundingClientRect();
    let top = r.bottom + 12;
    if (top + cardRect.height > window.innerHeight - 12) {
      top = r.top - cardRect.height - 12;
    }
    top = Math.min(Math.max(12, top), Math.max(12, window.innerHeight - cardRect.height - 12));
    let left = Math.min(r.left, window.innerWidth - cardRect.width - 16);
    left = Math.max(12, left);
    cardEl.style.top = top + 'px';
    cardEl.style.left = left + 'px';
  }

  cardEl.querySelector('.broj-guide-prev').addEventListener('click', () => prevStep());
  cardEl.querySelector('.broj-guide-skip').addEventListener('click', () => finishGuide());

  // 内容异步加载（题库列表等）会导致目标尺寸变化，稍后重画一次修正位置
  setTimeout(() => {
    if (guide.active && guide.step === step) drawStep(step);
  }, 800);
}

function showStep(step) {
  if (!guide.active) return;
  setStep(step);
  // 等目标元素渲染（抽屉动画等）
  let tries = 20;
  const tick = () => {
    const target = document.querySelector(STEPS[step] && STEPS[step].target);
    if (target) {
      renderStep(step);
    } else if (tries-- > 0) {
      setTimeout(tick, 150);
    }
  };
  tick();
}

/* ---------------- 步骤推进 ---------------- */

export function prevStep() {
  const step = guide.step;
  if (step <= 1) return;
  if (step === 2) {
    routerRef && routerRef.push('/home');
    return;
  }
  if (step === 3) {
    routerRef && routerRef.push('/problem');
    return;
  }
  showStep(step - 1);
}

/** 自测结果回调：通过进第 6 步（提交），没通过回第 3 步（改代码）。 */
export function onGuideTestResult(ac) {
  if (!guide.active || guide.step !== 5) return;
  if (ac) {
    showStep(6);
  } else {
    showStep(3);
  }
}

/** 完整通过引导时浮出的艺术字，3 秒后消失。 */
function showFinishText() {
  const el = document.createElement('div');
  el.className = 'broj-guide-finish';
  el.textContent = '通过引导，开始你的学习之旅吧';
  document.body.appendChild(el);
  setTimeout(() => {
    el.classList.add('out');
    setTimeout(() => {
      if (el.parentNode) el.parentNode.removeChild(el);
    }, 600);
  }, 3000);
}

/** 提交结果回调：AC 放烟花+艺术字并隐藏引导；没过回到第 3 步改代码。 */
export function onGuideSubmitResult(ac) {
  if (!guide.active) return;
  if (ac) {
    celebrate();
    showFinishText();
    // 完整走完一次：写后端 skipped=1，以后不再弹
    finishGuide();
  } else {
    showStep(3);
  }
}

/** 全局初始化：路由跟随 + 用户操作推进。只需调用一次。 */
export function initGuide(router) {
  if (started) return;
  started = true;
  routerRef = router;

  router.afterEach((to) => {
    if (!guide.active) return;
    const path = to.path || '';
    if (path === '/home' || path === '/') {
      showStep(1);
    } else if (path === '/problem') {
      showStep(2);
    } else if (path.startsWith('/problem/')) {
      showStep(3);
    }
  });

  // 用户操作推进：点「在线自测」→ 抽屉打开 → 输入 → 运行 → 提交
  document.addEventListener(
    'click',
    (e) => {
      if (!guide.active) return;
      const el = e.target instanceof Element ? e.target : null;
      if (!el) return;
      if (el.closest('#guide-tj-btn') && guide.step === 3) {
        showStep(4);
      }
      // 点「填充用例 N」是 Vue 直接赋值，不会触发 input 事件，必须单独监听
      if (el.closest('.tj-test-tag') && guide.step === 4) {
        showStep(5);
      }
    },
    true,
  );

  // 抽屉打开后重画第 4 步（目标在抽屉里，抽屉出现前定位不到）
  let drawerHandled = false;
  drawerTimer = setInterval(() => {
    if (!guide.active || guide.step !== 4) {
      drawerHandled = false;
      return;
    }
    if (drawerHandled) return;
    const drawer = document.querySelector('.test-judge-drawer');
    if (drawer && drawer.getBoundingClientRect().height > 10) {
      drawerHandled = true;
      drawStep(4);
    }
  }, 250);

  // 在用例框里输入 → 第 6 步
  document.addEventListener(
    'input',
    (e) => {
      if (!guide.active) return;
      const el = e.target instanceof Element ? e.target : null;
      if (!el) return;
      if (guide.step === 4 && el.closest('.test-judge-drawer')) {
        showStep(5);
      }
    },
    true,
  );

  // 点「运行自测」不直接推进：等自测结果回来，由 onGuideTestResult 决定
  // 通过 → 第 6 步提交；没通过 → 回第 3 步改代码

  // 窗口变化时重画
  window.addEventListener('resize', () => {
    if (guide.active && STEPS[guide.step]) renderStep(guide.step);
  });
}

/** 启动引导（首页卡片/帮助图标触发）。 */
export function startGuide() {
  guide.active = true;
  guide.show = false;
  showStep(1);
}

/** 首次 AC 的烟花（模仿洛谷的彩色爆炸）。 */
export function celebrate() {
  const colors = ['#ff595e', '#ffca3a', '#8ac926', '#1982c4', '#6a4c93', '#ff9f1c'];
  for (let i = 0; i < 7; i++) {
    setTimeout(() => {
      confetti({
        particleCount: 55 + Math.floor(Math.random() * 30),
        spread: 360,
        startVelocity: 22 + Math.random() * 12,
        ticks: 130,
        gravity: 0.55,
        scalar: 0.9,
        origin: { x: 0.15 + Math.random() * 0.7, y: 0.15 + Math.random() * 0.45 },
        colors,
        shapes: ['circle', 'square'],
        zIndex: 9999,
      });
    }, i * 320);
  }
}
