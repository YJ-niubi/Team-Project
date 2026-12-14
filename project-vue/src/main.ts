// 应用总入口：创建 Vue 应用 → 装插件 → 挂到 index.html 的 #app
import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'

createApp(App).use(router).use(ElementPlus).use(createPinia()).mount('#app')
