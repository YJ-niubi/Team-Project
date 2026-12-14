// 用户相关接口。后端接口约定见 project-admin/docs/接口约定.md
import request from '@/utils/request'

export interface UserVO {
  id: number
  username: string
  nickname: string
}

// request 的响应拦截器已经把后端 Result 拆成 { code, message, data }
export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

export interface LoginPayload {
  username: string
  password: string
}

export interface RegisterPayload {
  username: string
  password: string
  nickname?: string
}

export function login(data: LoginPayload) {
  return request.post('/user/login', data) as unknown as Promise<ApiResult<UserVO>>
}

export function register(data: RegisterPayload) {
  return request.post('/user/register', data) as unknown as Promise<ApiResult<UserVO>>
}
