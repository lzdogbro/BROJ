import hljs from 'highlight.js'
import 'highlight.js/styles/atom-one-light.css'

function highlightElement(el, binding) {
  Array.from(el.querySelectorAll('pre code')).forEach((target) => {
    if (binding.value) {
      target.textContent = binding.value
    }
    hljs.highlightElement(target)
  })
}

export default {
  install(app) {
    app.directive('highlight', {
      mounted(el, binding) {
        highlightElement(el, binding)
      },
      updated(el, binding) {
        highlightElement(el, binding)
      },
    })
  },
}
