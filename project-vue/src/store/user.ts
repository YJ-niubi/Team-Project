// 登录态：把当前用户存到 localStorage（KEY=ego_user），刷新后仍记得
const KEY = 'ego_user'

export function saveLoginUser(user: unknown) {
  localStorage.setItem(KEY, JSON.stringify(user))
}

export function getLoginUser() {
  const raw = localStorage.getItem(KEY)
  return raw ? JSON.parse(raw) : null
}

export function clearLoginUser() {
  localStorage.removeItem(KEY)
}
