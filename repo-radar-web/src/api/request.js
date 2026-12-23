import axios from 'axios'

// 统一请求实例：后端返回 { code, message, data }，code !== 0 视为失败
const request = axios.create({ baseURL: '/api', timeout: 15000 })

request.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code !== 0) {
        return Promise.reject(new Error(body.message || '请求失败'))
      }
      return body.data
    }
    return body
  },
  (err) => Promise.reject(err)
)

export default request
