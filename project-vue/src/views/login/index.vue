<script setup lang="ts">
// 登录 / 注册页：静态樱花隧道背景 + 代码生成的云雾、花瓣、Vue Bits 流体光标
// 交互：鼠标划过 → 云雾被推开 → 自动飘回原位；表单卡片聚光灯跟随鼠标
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { login, register } from '@/api/user'
import { saveLoginUser } from '@/store/user'
import MistCanvas from '@/components/login/MistCanvas.vue'
import SplashCursor from '@/components/login/SplashCursor.vue'
import bgWide from '@/assets/login/bg-sakura.jpg'
import bgTall from '@/assets/login/bg-sakura-mobile.jpg'

const wideBg = { backgroundImage: `url("${bgWide}")` }
const tallBg = { backgroundImage: `url("${bgTall}")` }

const reduceMotion =
  typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches

// 樱花同色系：月白 → 樱粉 → 桃粉 → 藕紫（去掉纯白，轨迹更柔）
const SPLASH_COLORS = ['#ffe3f0', '#ffc2dc', '#ff9ec4', '#d79bff', '#b487ff']

const compactQuery =
  typeof window !== 'undefined' ? window.matchMedia('(max-width: 768px)') : null
const compact = ref(compactQuery?.matches ?? false)

function onCompactChange(event: MediaQueryListEvent) {
  compact.value = event.matches
}

const mode = ref<'login' | 'register'>('login')
const loading = ref(false)
const shaking = ref(false)
const remember = ref(false)

const loginForm = reactive({ username: '', password: '' })
const registerForm = reactive({
  username: '',
  nickname: '',
  password: '',
  confirmPassword: '',
  agree: false
})

const loginFormRef = ref<FormInstance>()
const registerFormRef = ref<FormInstance>()

const REMEMBER_KEY = 'ego_login_username'
let shakeTimer: number | undefined

// ---------- 卡片聚光灯：指针位置 → CSS 变量，缓动跟随 ----------
const cardRef = ref<HTMLDivElement | null>(null)
const spot = { x: 50, y: 38, tx: 50, ty: 38, i: 0.35, ti: 0.35, raf: 0 }
let spotClock = 0

function paintSpot(now: number) {
  const el = cardRef.value
  if (!el) {
    spot.raf = 0
    return
  }
  // 按真实时间缓动，低帧率设备上也不会忽快忽慢
  const dt = Math.min(Math.max((now - spotClock) / 1000, 0.001), 0.2)
  spotClock = now
  const k = 1 - Math.exp(-dt * 12)
  const ki = 1 - Math.exp(-dt * 8)
  spot.x += (spot.tx - spot.x) * k
  spot.y += (spot.ty - spot.y) * k
  spot.i += (spot.ti - spot.i) * ki
  el.style.setProperty('--spot-x', `${spot.x.toFixed(2)}%`)
  el.style.setProperty('--spot-y', `${spot.y.toFixed(2)}%`)
  el.style.setProperty('--spot-i', spot.i.toFixed(3))
  const settled =
    Math.abs(spot.tx - spot.x) < 0.04 &&
    Math.abs(spot.ty - spot.y) < 0.04 &&
    Math.abs(spot.ti - spot.i) < 0.002
  if (settled) {
    spot.raf = 0
    return
  }
  spot.raf = requestAnimationFrame(paintSpot)
}

function wakeSpot() {
  if (!spot.raf) {
    spotClock = performance.now()
    spot.raf = requestAnimationFrame(paintSpot)
  }
}

function onPointerMove(event: PointerEvent) {
  const el = cardRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  if (!rect.width || !rect.height) return
  // 聚光灯方向始终跟随鼠标，位置限制在卡片周围一点范围内
  const rx = (event.clientX - rect.left) / rect.width
  const ry = (event.clientY - rect.top) / rect.height
  spot.tx = Math.min(1.15, Math.max(-0.15, rx)) * 100
  spot.ty = Math.min(1.15, Math.max(-0.15, ry)) * 100
  // 靠近卡片时最亮，远离时保留一层弱光
  const dx = Math.max(rect.left - event.clientX, 0, event.clientX - rect.right)
  const dy = Math.max(rect.top - event.clientY, 0, event.clientY - rect.bottom)
  spot.ti = Math.hypot(dx, dy) < 200 ? 1 : 0.4
  wakeSpot()
}

function dimSpot() {
  spot.ti = 0.4
  wakeSpot()
}

const confirmPasswordValidator = (
  _rule: unknown,
  value: string,
  callback: (error?: Error) => void
) => {
  if (!value) {
    callback(new Error('请再次输入密码'))
    return
  }
  if (value !== registerForm.password) {
    callback(new Error('两次输入的密码不一致'))
    return
  }
  callback()
}

const agreeValidator = (_rule: unknown, value: boolean, callback: (error?: Error) => void) => {
  if (value) callback()
  else callback(new Error('请先阅读并同意用户协议'))
}

const loginRules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' }
  ],
  nickname: [{ max: 20, message: '昵称最多 20 个字符', trigger: 'blur' }],
  password: [
    { required: true, message: '请设置密码', trigger: 'blur' },
    { min: 6, max: 20, message: '密码长度 6-20 位', trigger: 'blur' }
  ],
  confirmPassword: [{ validator: confirmPasswordValidator, trigger: 'blur' }],
  agree: [{ validator: agreeValidator, trigger: 'change' }]
}

function validateForm(form: FormInstance | undefined): Promise<boolean> {
  return new Promise((resolve) => {
    if (!form) {
      resolve(false)
      return
    }
    form.validate((valid) => resolve(valid))
  })
}

function errorText(error: unknown, fallback: string) {
  const e = error as {
    response?: { data?: { message?: string } }
    message?: string
    isAxiosError?: boolean
  }
  const serverMessage = e?.response?.data?.message
  if (serverMessage) return serverMessage
  if (e && !e.isAxiosError && e.message) return e.message
  return fallback
}

function triggerShake() {
  window.clearTimeout(shakeTimer)
  shaking.value = false
  requestAnimationFrame(() => {
    shaking.value = true
    shakeTimer = window.setTimeout(() => {
      shaking.value = false
    }, 560)
  })
}

function switchMode(next: 'login' | 'register') {
  if (mode.value === next) return
  mode.value = next
  nextTick(() => {
    loginFormRef.value?.clearValidate()
    registerFormRef.value?.clearValidate()
  })
}

async function handleLogin() {
  if (loading.value) return
  const valid = await validateForm(loginFormRef.value)
  if (!valid) {
    triggerShake()
    return
  }
  loading.value = true
  try {
    const res = await login({
      username: loginForm.username.trim(),
      password: loginForm.password
    })
    saveLoginUser(res.data)
    if (remember.value) localStorage.setItem(REMEMBER_KEY, loginForm.username.trim())
    else localStorage.removeItem(REMEMBER_KEY)
    const name = res.data?.nickname || res.data?.username || ''
    ElMessage.success(name ? `欢迎回来，${name}` : '登录成功')
  } catch (error) {
    ElMessage.error(errorText(error, '登录失败：请确认后端已在 8080 端口启动'))
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  if (loading.value) return
  const valid = await validateForm(registerFormRef.value)
  if (!valid) {
    triggerShake()
    return
  }
  loading.value = true
  try {
    const res = await register({
      username: registerForm.username.trim(),
      nickname: registerForm.nickname.trim() || undefined,
      password: registerForm.password
    })
    if (res.code !== 200) throw new Error(res.message || '注册失败')
    ElMessage.success('注册成功，请使用新账号登录')
    loginForm.username = registerForm.username.trim()
    registerForm.password = ''
    registerForm.confirmPassword = ''
    switchMode('login')
  } catch (error) {
    ElMessage.error(errorText(error, '注册失败：后端 /api/user/register 接口待接入'))
  } finally {
    loading.value = false
  }
}

function onForgot() {
  ElMessage.info('请联系管理员重置密码（重置功能待接入）')
}

onMounted(() => {
  const saved = localStorage.getItem(REMEMBER_KEY)
  if (saved) {
    loginForm.username = saved
    remember.value = true
  }
  const params = new URLSearchParams(window.location.search)
  if (params.get('mode') === 'register') mode.value = 'register'

  window.addEventListener('pointermove', onPointerMove, { passive: true })
  document.documentElement.addEventListener('mouseleave', dimSpot)
  compactQuery?.addEventListener('change', onCompactChange)
})

onBeforeUnmount(() => {
  window.clearTimeout(shakeTimer)
  cancelAnimationFrame(spot.raf)
  window.removeEventListener('pointermove', onPointerMove)
  document.documentElement.removeEventListener('mouseleave', dimSpot)
  compactQuery?.removeEventListener('change', onCompactChange)
})
</script>

<template>
  <div class="auth-page">
    <!-- 背景：静态樱花隧道 + 代码画的光束、云雾、花瓣、流体光标 -->
    <div class="stage" aria-hidden="true">
      <div class="stage__image stage__image--wide" :style="wideBg"></div>
      <div class="stage__image stage__image--tall" :style="tallBg"></div>
      <div class="stage__rays"></div>
      <div class="stage__bloom"></div>
      <div class="stage__vignette"></div>
      <MistCanvas class="stage__canvas" />
      <SplashCursor
        v-if="!reduceMotion"
        class="stage__fluid"
        :colors="SPLASH_COLORS"
        :rainbow="false"
        :color-speed="0.06"
        :intensity="0.28"
        :size="1.05"
        :force="0.5"
        :swirl="1.6"
        :trail="1.9"
        :momentum="1.2"
        :shading="0.2"
        :glow="0.5"
        :quality="compact ? 'low' : 'medium'"
        :click-splash="true"
        :intro="false"
        :contained="true"
        :z-index="2"
        theme="dark"
      />
    </div>

    <div class="shell">
      <section class="panel">
        <div ref="cardRef" class="card" :class="{ 'is-shaking': shaking }">
          <div class="card__glow" aria-hidden="true"></div>
          <div class="card__spot" aria-hidden="true"></div>

          <div class="tabs" role="tablist" aria-label="登录或注册">
            <span
              class="tabs__pill"
              :style="{ transform: `translateX(${mode === 'login' ? 0 : 100}%)` }"
              aria-hidden="true"
            ></span>
            <button
              type="button"
              role="tab"
              class="tabs__btn"
              :class="{ 'is-active': mode === 'login' }"
              :aria-selected="mode === 'login'"
              @click="switchMode('login')"
            >
              登录
            </button>
            <button
              type="button"
              role="tab"
              class="tabs__btn"
              :class="{ 'is-active': mode === 'register' }"
              :aria-selected="mode === 'register'"
              @click="switchMode('register')"
            >
              注册
            </button>
          </div>

          <p class="card__sub">
            {{ mode === 'login' ? '欢迎回来，继续未完成的旅程' : '创建账号，开启樱花之境' }}
          </p>

          <Transition name="swap" mode="out-in">
            <!-- 登录 -->
            <el-form
              v-if="mode === 'login'"
              key="login"
              ref="loginFormRef"
              class="form"
              :model="loginForm"
              :rules="loginRules"
              label-position="top"
              @submit.prevent="handleLogin"
            >
              <el-form-item label="账号" prop="username">
                <el-input
                  v-model="loginForm.username"
                  size="large"
                  placeholder="请输入用户名"
                  autocomplete="username"
                >
                  <template #prefix>
                    <svg
                      class="field-icon"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <circle cx="12" cy="8" r="3.4" />
                      <path d="M4.8 20c.9-3.6 3.8-5.6 7.2-5.6s6.3 2 7.2 5.6" />
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item label="密码" prop="password">
                <el-input
                  v-model="loginForm.password"
                  size="large"
                  type="password"
                  show-password
                  placeholder="请输入密码"
                  autocomplete="current-password"
                >
                  <template #prefix>
                    <svg
                      class="field-icon"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <rect x="4.6" y="10.2" width="14.8" height="9.4" rx="2.6" />
                      <path d="M8.4 10.2V7.8a3.6 3.6 0 0 1 7.2 0v2.4" />
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <div class="form-row">
                <el-checkbox v-model="remember" label="记住账号" />
                <button type="button" class="link" @click="onForgot">忘记密码？</button>
              </div>

              <el-button class="submit" native-type="submit" :loading="loading">
                {{ loading ? '登录中…' : '登 录' }}
              </el-button>

              <p class="switch-line">
                还没有账号？
                <button type="button" class="link link--strong" @click="switchMode('register')">
                  立即注册
                </button>
              </p>
            </el-form>

            <!-- 注册 -->
            <el-form
              v-else
              key="register"
              ref="registerFormRef"
              class="form"
              :model="registerForm"
              :rules="registerRules"
              label-position="top"
              @submit.prevent="handleRegister"
            >
              <el-form-item label="账号" prop="username">
                <el-input
                  v-model="registerForm.username"
                  size="large"
                  placeholder="请输入账号（邮箱等任意格式均可）"
                  autocomplete="username"
                >
                  <template #prefix>
                    <svg
                      class="field-icon"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <circle cx="12" cy="8" r="3.4" />
                      <path d="M4.8 20c.9-3.6 3.8-5.6 7.2-5.6s6.3 2 7.2 5.6" />
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item label="昵称（选填）" prop="nickname">
                <el-input
                  v-model="registerForm.nickname"
                  size="large"
                  placeholder="想让别人怎么称呼你"
                  autocomplete="nickname"
                >
                  <template #prefix>
                    <svg
                      class="field-icon"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <path d="M12 4.6l1.5 4.2 4.2 1.5-4.2 1.5L12 16l-1.5-4.2L6.3 10.3l4.2-1.5z" />
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item label="密码" prop="password">
                <el-input
                  v-model="registerForm.password"
                  size="large"
                  type="password"
                  show-password
                  placeholder="6-20 位密码"
                  autocomplete="new-password"
                >
                  <template #prefix>
                    <svg
                      class="field-icon"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <rect x="4.6" y="10.2" width="14.8" height="9.4" rx="2.6" />
                      <path d="M8.4 10.2V7.8a3.6 3.6 0 0 1 7.2 0v2.4" />
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item label="确认密码" prop="confirmPassword">
                <el-input
                  v-model="registerForm.confirmPassword"
                  size="large"
                  type="password"
                  show-password
                  placeholder="请再次输入密码"
                  autocomplete="new-password"
                >
                  <template #prefix>
                    <svg
                      class="field-icon"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.6"
                      stroke-linecap="round"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <rect x="4.6" y="10.2" width="14.8" height="9.4" rx="2.6" />
                      <path d="M8.4 10.2V7.8a3.6 3.6 0 0 1 7.2 0v2.4" />
                    </svg>
                  </template>
                </el-input>
              </el-form-item>

              <el-form-item class="agree-item" prop="agree">
                <el-checkbox v-model="registerForm.agree" class="agree">
                  我已阅读并同意《用户协议》与《隐私政策》
                </el-checkbox>
              </el-form-item>

              <el-button class="submit" native-type="submit" :loading="loading">
                {{ loading ? '注册中…' : '注 册' }}
              </el-button>

              <p class="switch-line">
                已有账号？
                <button type="button" class="link link--strong" @click="switchMode('login')">
                  返回登录
                </button>
              </p>
            </el-form>
          </Transition>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  --pink-100: #fff4fa;
  --pink-200: #ffd3e6;
  --pink-300: #ff9ec4;
  --violet: #c58bff;
  --text-dim: rgba(255, 240, 247, 0.7);

  position: fixed;
  inset: 0;
  z-index: 1;
  display: flex;
  overflow-x: hidden;
  overflow-y: auto;
  color: var(--pink-100);
  background: #0c0510;
  font-family: 'PingFang SC', 'Microsoft YaHei', 'Segoe UI', system-ui, -apple-system, sans-serif;
  -webkit-font-smoothing: antialiased;
}

.auth-page,
.auth-page *,
.auth-page *::before,
.auth-page *::after {
  box-sizing: border-box;
}

/* ---------- 背景层 ---------- */
.stage {
  position: absolute;
  inset: 0;
  z-index: 0;
  overflow: hidden;
  pointer-events: none;
}

.stage__image {
  position: absolute;
  inset: -4%;
  background-position: center;
  background-size: cover;
  background-repeat: no-repeat;
  filter: brightness(0.94) saturate(1.05) contrast(1.02);
  transform: scale(1.02);
  animation: ken-burns 52s ease-in-out infinite alternate;
  will-change: transform;
}

.stage__image--tall {
  display: none;
}

.stage__rays {
  position: absolute;
  inset: -12%;
  background:
    radial-gradient(36% 28% at 56% 25%, rgba(255, 226, 240, 0.42), rgba(255, 226, 240, 0) 72%),
    radial-gradient(30% 36% at 70% 58%, rgba(255, 191, 226, 0.14), transparent 74%);
  filter: blur(40px);
  mix-blend-mode: screen;
  opacity: 0.38;
  animation: rays-breathe 11s ease-in-out infinite alternate;
}

.stage__rays::after {
  content: '';
  position: absolute;
  inset: 0;
  background: repeating-linear-gradient(
    104deg,
    transparent 0 84px,
    rgba(255, 220, 238, 0.1) 84px 118px,
    transparent 118px 196px
  );
  filter: blur(26px);
  mix-blend-mode: screen;
  opacity: 0.28;
  animation: rays-drift 26s ease-in-out infinite alternate;
}

.stage__bloom {
  position: absolute;
  left: 50%;
  bottom: -18%;
  width: 92%;
  height: 62%;
  transform: translateX(-50%);
  background: radial-gradient(ellipse at center, rgba(255, 170, 210, 0.16), transparent 66%);
  filter: blur(34px);
  mix-blend-mode: screen;
  animation: bloom-breathe 9s ease-in-out infinite alternate;
}

.stage__vignette {
  position: absolute;
  inset: 0;
  background:
    linear-gradient(
      100deg,
      rgba(11, 5, 15, 0.9) 0%,
      rgba(13, 6, 17, 0.6) 30%,
      rgba(14, 7, 18, 0.16) 55%,
      rgba(12, 5, 16, 0.46) 100%
    ),
    radial-gradient(120% 85% at 50% 40%, rgba(10, 4, 14, 0) 34%, rgba(8, 3, 12, 0.6) 100%),
    linear-gradient(to top, rgba(7, 3, 10, 0.88) 0%, rgba(7, 3, 10, 0) 44%);
}

.stage__canvas {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

/* Vue Bits SplashCursor：樱花色流体 + 轻模糊，做出雾蒙蒙的光 */
.stage__fluid {
  filter: blur(7px) saturate(1.05);
  opacity: 0.82;
  mix-blend-mode: screen;
}

/* ---------- 布局 ---------- */
.shell {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 100%;
  margin: auto;
  padding: clamp(28px, 5vh, 60px) clamp(20px, 5vw, 64px);
}

.panel {
  width: min(424px, 100%);
  animation: card-in 0.95s cubic-bezier(0.16, 0.84, 0.3, 1) 0.12s both;
}

/* ---------- 卡片 ---------- */
.card {
  --spot-x: 50%;
  --spot-y: 38%;
  --spot-i: 0.35;

  position: relative;
  padding: clamp(24px, 2.6vw, 34px) clamp(22px, 2.6vw, 34px) 26px;
  border: 1px solid rgba(255, 214, 235, 0.18);
  border-radius: 26px;
  background:
    radial-gradient(
      380px circle at var(--spot-x) var(--spot-y),
      rgb(255 190 220 / calc(0.26 * var(--spot-i))) 0%,
      rgb(255 190 220 / 0) 64%
    ),
    linear-gradient(158deg, rgba(46, 24, 46, 0.7), rgba(20, 11, 24, 0.62) 55%, rgba(28, 14, 30, 0.7));
  box-shadow:
    0 34px 90px -34px rgba(0, 0, 0, 0.9),
    0 1px 0 rgba(255, 255, 255, 0.16) inset,
    0 0 0 1px rgba(255, 255, 255, 0.02) inset;
  backdrop-filter: blur(24px) saturate(150%);
  -webkit-backdrop-filter: blur(24px) saturate(150%);
  isolation: isolate;
}

.card::before {
  content: '';
  position: absolute;
  inset: -1px;
  z-index: -1;
  padding: 1px;
  border-radius: inherit;
  background: linear-gradient(
    140deg,
    rgba(255, 183, 214, 0.6),
    rgba(255, 255, 255, 0) 42%,
    rgba(197, 139, 255, 0.5)
  );
  -webkit-mask:
    linear-gradient(#000 0 0) content-box,
    linear-gradient(#000 0 0);
  -webkit-mask-composite: xor;
  mask-composite: exclude;
  opacity: 0.75;
  pointer-events: none;
}

/* 外圈光晕：跟着鼠标走的聚光灯 */
.card__glow {
  position: absolute;
  inset: -24px;
  z-index: -2;
  border-radius: 48px;
  background: radial-gradient(
    290px circle at var(--spot-x) var(--spot-y),
    rgb(255 170 210 / calc(0.7 * var(--spot-i))),
    rgb(255 170 210 / 0) 70%
  );
  filter: blur(22px);
  pointer-events: none;
}

/* 边缘高光：一圈只显示描边的径向光 */
.card__spot {
  position: absolute;
  inset: -1.5px;
  z-index: 1;
  padding: 1.5px;
  border-radius: inherit;
  background: radial-gradient(
    220px circle at var(--spot-x) var(--spot-y),
    rgb(255 208 232 / calc(0.95 * var(--spot-i))),
    rgb(255 208 232 / 0) 72%
  );
  -webkit-mask:
    linear-gradient(#000 0 0) content-box,
    linear-gradient(#000 0 0);
  -webkit-mask-composite: xor;
  mask:
    linear-gradient(#000 0 0) content-box,
    linear-gradient(#000 0 0);
  mask-composite: exclude;
  filter: drop-shadow(0 0 14px rgb(255 150 200 / calc(0.85 * var(--spot-i))));
  pointer-events: none;
}

.card.is-shaking {
  animation: shake 0.56s cubic-bezier(0.36, 0.07, 0.19, 0.97);
}

/* 切换标签 */
.tabs {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 1fr;
  padding: 4px;
  border: 1px solid rgba(255, 255, 255, 0.07);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.055);
}

.tabs__pill {
  position: absolute;
  top: 4px;
  left: 4px;
  width: calc(50% - 4px);
  height: calc(100% - 8px);
  border-radius: 10px;
  background: linear-gradient(135deg, #ffb8d5, #ff95c0 46%, #c58bff);
  box-shadow: 0 8px 20px -8px rgba(255, 125, 180, 0.9);
  transition: transform 0.42s cubic-bezier(0.22, 0.9, 0.28, 1);
}

.tabs__btn {
  position: relative;
  z-index: 1;
  height: 38px;
  border: 0;
  background: none;
  color: rgba(255, 240, 247, 0.62);
  font-size: 14px;
  letter-spacing: 0.2em;
  text-indent: 0.2em;
  cursor: pointer;
  transition: color 0.3s ease;
}

.tabs__btn.is-active {
  color: #30132a;
  font-weight: 600;
}

.tabs__btn:focus-visible {
  outline: 2px solid rgba(255, 183, 214, 0.8);
  outline-offset: 2px;
  border-radius: 10px;
}

.card__sub {
  margin: 18px 0 20px;
  font-size: 12.5px;
  letter-spacing: 0.08em;
  color: rgba(255, 236, 244, 0.5);
}

/* 表单 */
.form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.form :deep(.el-form-item__label) {
  margin-bottom: 2px;
  padding-bottom: 4px;
  font-size: 12px;
  line-height: 1.4;
  letter-spacing: 0.12em;
  color: rgba(255, 240, 247, 0.68);
}

.form :deep(.el-form-item__error) {
  padding-top: 3px;
  font-size: 11.5px;
  color: #ff9db2;
}

.form :deep(.el-input__wrapper) {
  padding: 2px 14px;
  border-radius: 12px;
  background: rgba(15, 7, 18, 0.46);
  box-shadow: inset 0 0 0 1px rgba(255, 214, 235, 0.15);
  transition:
    background 0.3s ease,
    box-shadow 0.3s ease;
}

.form :deep(.el-input__wrapper:hover) {
  box-shadow: inset 0 0 0 1px rgba(255, 214, 235, 0.28);
}

.form :deep(.el-input__wrapper.is-focus) {
  background: rgba(44, 20, 44, 0.6);
  box-shadow:
    inset 0 0 0 1px rgba(255, 158, 196, 0.9),
    0 0 24px -6px rgba(255, 120, 180, 0.6);
}

.form :deep(.el-input__inner) {
  height: 42px;
  color: #fff6fb;
  font-size: 14px;
  letter-spacing: 0.02em;
}

.form :deep(.el-input__inner::placeholder) {
  color: rgba(255, 240, 247, 0.32);
}

.form :deep(.el-input__inner:-webkit-autofill) {
  -webkit-text-fill-color: #fff6fb;
  -webkit-box-shadow: 0 0 0 1000px #2a1630 inset;
  caret-color: #fff6fb;
  transition: background-color 9999s ease-out;
}

.form :deep(.el-input__prefix),
.form :deep(.el-input__suffix) {
  color: rgba(255, 198, 225, 0.55);
}

.form :deep(.el-input__suffix-inner) {
  color: rgba(255, 198, 225, 0.55);
}

.form :deep(.el-form-item.is-error .el-input__wrapper) {
  box-shadow: inset 0 0 0 1px rgba(255, 120, 140, 0.75);
}

.field-icon {
  width: 16px;
  height: 16px;
  margin-right: 2px;
}

.form-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: -2px 0 16px;
}

.form :deep(.el-checkbox) {
  height: auto;
}

.form :deep(.el-checkbox__inner) {
  border-color: rgba(255, 214, 235, 0.35);
  background: rgba(255, 255, 255, 0.04);
}

.form :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
  border-color: #ff9ec4;
  background: linear-gradient(135deg, #ffb8d5, #c58bff);
}

.form :deep(.el-checkbox__label) {
  font-size: 12.5px;
  color: rgba(255, 240, 247, 0.6);
}

.form :deep(.el-checkbox__input.is-checked + .el-checkbox__label) {
  color: rgba(255, 240, 247, 0.78);
}

.form :deep(.agree-item) {
  margin-bottom: 14px;
}

.form :deep(.agree-item .el-form-item__content) {
  line-height: 1.5;
}

.form :deep(.agree .el-checkbox__label) {
  font-size: 12px;
  color: rgba(255, 240, 247, 0.52);
}

.link {
  padding: 0;
  border: 0;
  background: none;
  color: rgba(255, 179, 208, 0.85);
  font-size: 12.5px;
  letter-spacing: 0.04em;
  cursor: pointer;
  transition: color 0.25s ease;
}

.link:hover {
  color: #ffd3e6;
  text-decoration: underline;
  text-underline-offset: 3px;
}

.link--strong {
  color: #ffc0da;
  font-weight: 600;
}

/* 主按钮 */
.form :deep(.el-button.submit) {
  --el-button-bg-color: transparent;
  --el-button-border-color: transparent;
  --el-button-text-color: #2b1226;
  --el-button-hover-bg-color: transparent;
  --el-button-hover-border-color: transparent;
  --el-button-hover-text-color: #2b1226;
  --el-button-active-bg-color: transparent;
  --el-button-active-border-color: transparent;
  --el-button-active-text-color: #2b1226;

  position: relative;
  width: 100%;
  height: 48px;
  margin-top: 4px;
  overflow: hidden;
  border: 0;
  border-radius: 13px;
  background: linear-gradient(120deg, #ffb8d5, #ff8fbe 46%, #c58bff);
  box-shadow: 0 18px 36px -18px rgba(255, 110, 170, 0.95);
  color: #2b1226;
  font-size: 14.5px;
  font-weight: 600;
  letter-spacing: 0.28em;
  text-indent: 0.28em;
  transition:
    transform 0.28s ease,
    box-shadow 0.28s ease,
    filter 0.28s ease;
}

.form :deep(.el-button.submit::before) {
  content: '';
  position: absolute;
  top: 0;
  left: -55%;
  width: 42%;
  height: 100%;
  background: linear-gradient(100deg, transparent, rgba(255, 255, 255, 0.6), transparent);
  transform: skewX(-18deg);
  animation: shine 5.4s ease-in-out infinite;
  pointer-events: none;
}

.form :deep(.el-button.submit:hover) {
  filter: brightness(1.05);
  transform: translateY(-1px);
  box-shadow: 0 22px 42px -18px rgba(255, 110, 170, 1);
}

.form :deep(.el-button.submit:active) {
  transform: translateY(0) scale(0.995);
}

.form :deep(.el-button.submit.is-loading) {
  filter: saturate(0.9);
}

.form :deep(.el-button.submit span) {
  position: relative;
  z-index: 1;
}

.switch-line {
  margin: 16px 0 0;
  text-align: center;
  font-size: 12.5px;
  letter-spacing: 0.04em;
  color: rgba(255, 236, 244, 0.48);
}

/* ---------- 切换动画 ---------- */
.swap-enter-active {
  transition:
    opacity 0.24s ease 0.04s,
    transform 0.28s cubic-bezier(0.16, 0.84, 0.3, 1) 0.04s;
}

.swap-leave-active {
  transition:
    opacity 0.12s ease,
    transform 0.14s ease;
}

.swap-enter-from {
  opacity: 0;
  transform: translateY(10px);
}

.swap-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

/* ---------- 关键帧 ---------- */
@keyframes ken-burns {
  from {
    transform: scale(1.02) translate3d(0, 0, 0);
  }
  to {
    transform: scale(1.075) translate3d(-1.2%, -1%, 0);
  }
}

@keyframes rays-breathe {
  from {
    opacity: 0.5;
    transform: scale(1) translateY(0);
  }
  to {
    opacity: 0.78;
    transform: scale(1.04) translateY(-1%);
  }
}

@keyframes rays-drift {
  from {
    transform: translate3d(-2%, 0, 0);
    opacity: 0.3;
  }
  to {
    transform: translate3d(2%, 1%, 0);
    opacity: 0.55;
  }
}

@keyframes bloom-breathe {
  from {
    opacity: 0.4;
    transform: translateX(-50%) scale(1);
  }
  to {
    opacity: 0.68;
    transform: translateX(-50%) scale(1.06);
  }
}

@keyframes shine {
  0%,
  68% {
    left: -55%;
  }
  86%,
  100% {
    left: 125%;
  }
}

@keyframes card-in {
  from {
    opacity: 0;
    transform: translateY(30px) scale(0.985);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

@keyframes shake {
  10%,
  90% {
    transform: translateX(-6px);
  }
  20%,
  80% {
    transform: translateX(7px);
  }
  30%,
  50%,
  70% {
    transform: translateX(-9px);
  }
  40%,
  60% {
    transform: translateX(9px);
  }
}

/* ---------- 响应式 ---------- */
@media (max-width: 640px) {
  .shell {
    padding: 26px 16px 34px;
  }

  .card {
    padding: 22px 20px;
    border-radius: 22px;
  }
}

@media (max-aspect-ratio: 4/5) {
  .stage__image--wide {
    display: none;
  }

  .stage__image--tall {
    display: block;
  }
}

@media (prefers-reduced-motion: reduce) {
  .stage__image,
  .stage__rays,
  .stage__rays::after,
  .stage__bloom,
  .panel,
  .card,
  .tabs__pill {
    animation: none !important;
    transition-duration: 0.01ms !important;
  }
}
</style>
