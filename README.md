# project — 团队基础项目

最小可开发地基：前端登录 / 注册页（樱花隧道背景 + 鼠标拨雾 + Vue Bits 流体光标 + 聚光灯卡片），后端一个 Spring Boot 空骨架 + 建库 SQL + 接口约定。

## 目录
- `project-vue/`：前端，Vue3 + Vite5 + TS + Element Plus + axios + pinia + vue-router
- `project-admin/`：后端骨架，Spring Boot 3.3.2 / JDK 21 / MyBatis-Plus / MySQL 8

## 前端启动
```bash
cd project-vue
npm install
npm run dev
```
浏览器打开 Vite 提示的地址（默认 http://localhost:5173），进入 `/login`。
登录页支持「登录 / 注册」切换，也可用 `/login?mode=register` 直接打开注册。
已用 `npm run build` 验证可构建。

## 后端启动（需团队自行完成）
1. 安装 JDK 21、Maven 3.9.x
2. 执行 `project-admin/sql/init.sql` 建库建表
3. 复制 `project-admin/src/main/resources/application-example.yml` 为 `application.yml`，填本地 MySQL 密码
4. 用 IDEA 打开 `project-admin` 启动（默认 8080）

## 当前状态 / 待办
- 前端登录页已对接 `POST /api/user/login`，注册页已对接 `POST /api/user/register`；两个后端接口均未实现，未实现前提交会提示失败（属正常）
- 登录页视觉：静态樱花隧道底图 + Canvas 绘制的云雾 / 花瓣 / 光束 + Vue Bits `SplashCursor` 流体光标（樱花色、雾化）；登录 / 注册卡片居中，边框高光与光晕跟随鼠标形成聚光灯
- 流体光标依赖 WebGL2；浏览器不支持或系统开启「减少动态效果」时会自动隐藏，其余效果不受影响
- 接口格式见 `project-admin/docs/接口约定.md`
- 本地基未初始化 Git，分支策略（如 dev）待团队统一后建立
