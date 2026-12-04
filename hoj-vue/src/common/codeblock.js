
import $ from 'jquery'
import myMessage from '@/common/message';
import { copyText } from '@/common/clipboard';

// 只装饰旧版 Markdown 阅读区域（.markdown-body）；实时编辑器（v-md-editor 的
// github-markdown-body 预览）由自己的行号 / 复制 / 高亮插件负责，互不干扰。
export const addCodeBtn = _ => {
  $('.markdown-body pre code').each(function () {
    $(this).parent().children('.pre-numbering, .code-copy').remove()
    let lines = $(this).text().split('\n').length - 1
    //添加有序列表
    let $numbering = $('<ol/>').addClass('pre-numbering')
    //添加复制按钮，此处使用的是element-ui icon 图标
    let $copy = $('<i title="copy"> COPY</i>').addClass('code-copy')
    $(this)
      .parent()
      .append($numbering)
      .append($copy)
    for (let i = 0; i <= lines; i++) {
      $numbering.append($('<li/>'))
    }
  })
  // 监听复制按钮点击事件（用现代剪贴板 API，废弃 document.execCommand）
  $('.markdown-body pre i.code-copy').off('click.codeCopy').on('click.codeCopy', e => {
    let text = $(e.target).siblings('code').text()
    copyText(text).then(() => myMessage.success('success'))
  })
}
