// axios 统一封装：自动带 /api 前缀，拦截器把后端 Result 拆成 data
// 后端登录接口尚未实现，调用失败会由页面提示，不影响地基构建
import axios from 'axios'

const request = axios.create({ baseURL: '/api', timeout: 10000 })

request.interceptors.response.use(
  (res) => res.data,
  (err) => Promise.reject(err)
)

export default request
