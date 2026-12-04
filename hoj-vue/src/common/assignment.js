// 作业内字母仅表示当前列表顺序，不作为题目标识或提交参数。
export function assignmentLabel(index) {
  let label = '';
  for (let n = index + 1; n > 0; n = Math.floor((n - 1) / 26)) {
    label = String.fromCharCode(65 + (n - 1) % 26) + label;
  }
  return label;
}
