import { ElMessage } from 'element-plus'

let messageInstance = null

const message = function (type, msg, duration = 4000) {
  if (messageInstance != null) {
    messageInstance.close()
  }
  messageInstance = ElMessage({
    type: type,
    message: msg,
    duration: duration,
    offset: 50,
    showClose: true,
    grouping: true,
  })
  return messageInstance
}

const error = (msg) => message('error', msg)
const success = (msg) => message('success', msg)
const info = (msg) => message('info', msg)
const warning = (msg) => message('warning', msg)
const loading = (msg) => message('loading', msg)

const mMessage = { error, success, info, warning, loading, message }

export default mMessage
