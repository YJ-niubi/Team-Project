// 路由表：网址 → 页面。当前只有登录页，/ 统一重定向到 /login
import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('@/views/login/index.vue') },
    { path: '/', redirect: '/login' }
  ]
})

export default router
