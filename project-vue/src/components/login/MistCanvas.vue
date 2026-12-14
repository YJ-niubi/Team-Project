<script setup lang="ts">
// 云雾 + 花瓣 Canvas 层
// 思路：粒子被鼠标推开 → 弹簧把它慢慢拉回原位 → 摩擦让动作柔和
// 全部由代码绘制，盖在静态背景图之上，所以整层雾都能被鼠标拨开
import { onBeforeUnmount, onMounted, ref } from 'vue'

interface Puff {
  hx: number
  hy: number
  x: number
  y: number
  vx: number
  vy: number
  r: number
  alpha: number
  phase: number
  drift: number
  speed: number
}

interface Petal {
  x: number
  y: number
  size: number
  vx: number
  vy: number
  rot: number
  vr: number
  alpha: number
  tone: number
  sway: number
  phase: number
  near: boolean
}

const canvasRef = ref<HTMLCanvasElement | null>(null)

const puffs: Puff[] = []
const petals: Petal[] = []

const PETAL_TONES = [
  'rgba(255, 214, 236, ',
  'rgba(255, 186, 216, ',
  'rgba(255, 238, 247, ',
  'rgba(238, 168, 208, '
]

const INFLUENCE = 240 // 鼠标影响半径（px）
const spriteSize = 192

let ctx: CanvasRenderingContext2D | null = null
let sprite: HTMLCanvasElement | null = null
let rafId = 0
let width = 0
let height = 0
let dpr = 1
let time = 0
let lastFrame = 0
let running = false
let resizeTimer: number | undefined
let glowX = 0
let glowY = 0
let glowOn = false

const pointer = { x: -9999, y: -9999, active: false, speed: 0 }
const lastPointer = { x: 0, y: 0, t: 0 }

const reduced =
  typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches

/** 预渲染一张柔和的白色雾团，之后每帧只做 drawImage，比反复生成渐变快得多 */
function createSprite(): HTMLCanvasElement | null {
  const canvas = document.createElement('canvas')
  canvas.width = spriteSize
  canvas.height = spriteSize
  const g = canvas.getContext('2d')
  if (!g) return null
  const half = spriteSize / 2
  const grad = g.createRadialGradient(half, half, 0, half, half, half)
  grad.addColorStop(0, 'rgba(255, 244, 251, 0.72)')
  grad.addColorStop(0.3, 'rgba(255, 224, 242, 0.38)')
  grad.addColorStop(0.62, 'rgba(236, 194, 255, 0.14)')
  grad.addColorStop(1, 'rgba(236, 194, 255, 0)')
  g.fillStyle = grad
  g.fillRect(0, 0, spriteSize, spriteSize)
  return canvas
}

function createPetal(y: number, near: boolean): Petal {
  // 近层花瓣大而快、颜色实；远层花瓣小而慢、透明度低，形成景深
  return {
    x: Math.random() * width,
    y,
    size: near ? 7 + Math.random() * 7 : 3 + Math.random() * 4,
    vx: near ? -0.35 + Math.random() * 0.7 : -0.2 + Math.random() * 0.4,
    vy: near ? 0.5 + Math.random() * 0.75 : 0.2 + Math.random() * 0.35,
    rot: Math.random() * Math.PI * 2,
    vr: near ? -0.035 + Math.random() * 0.07 : -0.015 + Math.random() * 0.03,
    alpha: near ? 0.55 + Math.random() * 0.35 : 0.22 + Math.random() * 0.3,
    tone: Math.floor(Math.random() * PETAL_TONES.length),
    sway: near ? 0.5 + Math.random() * 0.9 : 0.2 + Math.random() * 0.5,
    phase: Math.random() * Math.PI * 2,
    near
  }
}

function seed() {
  puffs.length = 0
  petals.length = 0
  const small = width < 768

  // 雾团：六成集中在画面中下部，像山谷里的薄雾
  const puffCount = small ? 40 : 64
  for (let i = 0; i < puffCount; i++) {
    const r = (small ? 60 : 92) + Math.random() * (small ? 100 : 168)
    const low = Math.random() < 0.62
    const hx = Math.random() * width
    const hy = Math.min(height * (low ? 0.4 + Math.random() * 0.62 : Math.random() * 0.58), height + 40)
    puffs.push({
      hx,
      hy,
      x: hx,
      y: hy,
      vx: 0,
      vy: 0,
      r,
      alpha: 0.1 + Math.random() * 0.1,
      phase: Math.random() * Math.PI * 2,
      drift: 12 + Math.random() * 34,
      speed: 0.1 + Math.random() * 0.35
    })
  }

  // 先放远层、再放近层，绘制顺序自然形成前后关系
  const farCount = small ? 26 : 64
  const nearCount = small ? 18 : 40
  for (let i = 0; i < farCount; i++) petals.push(createPetal(Math.random() * height, false))
  for (let i = 0; i < nearCount; i++) petals.push(createPetal(Math.random() * height, true))
}

function resize() {
  const canvas = canvasRef.value
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  width = Math.max(1, rect.width)
  height = Math.max(1, rect.height)
  dpr = Math.min(window.devicePixelRatio || 1, 2)
  canvas.width = Math.round(width * dpr)
  canvas.height = Math.round(height * dpr)
  ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  seed()
  if (reduced) {
    step(1)
    draw()
  }
}

function step(dt: number) {
  const t = time

  for (const p of puffs) {
    // 老家本身也在缓慢飘动，雾才像活的
    const hx = p.hx + Math.sin(t * p.speed + p.phase) * p.drift
    const hy = p.hy + Math.cos(t * p.speed * 0.8 + p.phase) * p.drift * 0.6

    const dx = p.x - pointer.x
    const dy = p.y - pointer.y
    const dist = Math.hypot(dx, dy)

    if (pointer.active && dist < INFLUENCE && dist > 0.001) {
      const falloff = 1 - dist / INFLUENCE
      const force = falloff * falloff * (4.4 + pointer.speed * 0.12) * dt
      // 朝远离鼠标的方向推
      p.vx += (dx / dist) * force
      p.vy += (dy / dist) * force
      // 再加一点切向力，雾会“翻涌”而不是直线散开
      p.vx += (-dy / dist) * force * 0.35
      p.vy += (dx / dist) * force * 0.35
    }

    // 橡皮筋：慢慢飘回老家
    p.vx += (hx - p.x) * 0.012 * dt
    p.vy += (hy - p.y) * 0.012 * dt

    // 摩擦
    const damp = Math.pow(0.94, dt)
    p.vx *= damp
    p.vy *= damp

    p.x += p.vx * dt
    p.y += p.vy * dt
  }

  for (const q of petals) {
    q.rot += q.vr * dt
    q.x += (q.vx + Math.sin(t * 1.1 + q.phase) * q.sway * 0.5) * dt
    q.y += q.vy * dt

    const dx = q.x - pointer.x
    const dy = q.y - pointer.y
    const dist = Math.hypot(dx, dy)
    const reach = q.near ? 170 : 100
    if (pointer.active && dist < reach && dist > 0.001) {
      const f = (1 - dist / reach) * (q.near ? 1 : 0.5) * dt
      q.x += (dx / dist) * f
      q.y += (dy / dist) * f
    }

    if (q.y > height + 24) Object.assign(q, createPetal(-24, q.near))
    if (q.x < -40) q.x = width + 30
    if (q.x > width + 40) q.x = -30
  }
}

function drawPetals() {
  if (!ctx) return
  for (const p of petals) {
    const s = p.size
    ctx.save()
    ctx.translate(p.x, p.y)
    ctx.rotate(p.rot)
    ctx.beginPath()
    ctx.moveTo(0, -s)
    ctx.bezierCurveTo(s * 0.78, -s * 0.6, s * 0.66, s * 0.62, 0, s)
    ctx.bezierCurveTo(-s * 0.66, s * 0.62, -s * 0.78, -s * 0.6, 0, -s)
    ctx.fillStyle = PETAL_TONES[p.tone] + p.alpha + ')'
    ctx.fill()
    ctx.restore()
  }
}

function draw() {
  if (!ctx) return
  ctx.clearRect(0, 0, width, height)

  if (sprite) {
    // 鼠标周围的一圈微光，像光被雾散射开
    if (glowOn) {
      const size = Math.max(300, width * 0.22)
      ctx.globalCompositeOperation = 'lighter'
      ctx.globalAlpha = 0.12
      ctx.drawImage(sprite, glowX - size / 2, glowY - size / 2, size, size)
      ctx.globalCompositeOperation = 'source-over'
      ctx.globalAlpha = 1
    }

    for (const p of puffs) {
      ctx.globalAlpha = p.alpha
      ctx.drawImage(sprite, p.x - p.r, p.y - p.r, p.r * 2, p.r * 2)
    }
    ctx.globalAlpha = 1
  }

  drawPetals()
}

function tick(now: number) {
  const dt = Math.min(Math.max((now - lastFrame) / 16.667, 0.25), 2.5)
  lastFrame = now
  time += dt / 60
  pointer.speed *= Math.pow(0.9, dt)

  if (pointer.active) {
    if (!glowOn) {
      glowX = pointer.x
      glowY = pointer.y
      glowOn = true
    }
    const ease = Math.min(1, 0.12 * dt)
    glowX += (pointer.x - glowX) * ease
    glowY += (pointer.y - glowY) * ease
  }

  step(dt)
  draw()
  rafId = requestAnimationFrame(tick)
}

function start() {
  if (running || reduced) return
  running = true
  lastFrame = performance.now()
  rafId = requestAnimationFrame(tick)
}

function stop() {
  running = false
  cancelAnimationFrame(rafId)
}

function onResize() {
  window.clearTimeout(resizeTimer)
  resizeTimer = window.setTimeout(() => {
    resize()
  }, 140)
}

function onPointerMove(event: PointerEvent) {
  const canvas = canvasRef.value
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  const x = event.clientX - rect.left
  const y = event.clientY - rect.top

  pointer.x = x
  pointer.y = y
  pointer.active = true

  const now = performance.now()
  const dt = Math.max(now - lastPointer.t, 1)
  pointer.speed = Math.min(Math.hypot(x - lastPointer.x, y - lastPointer.y) / dt * 16.7, 42)
  lastPointer.x = x
  lastPointer.y = y
  lastPointer.t = now
}

function onPointerDown() {
  // 点击时给周围雾团一次向外的小爆发
  for (const p of puffs) {
    const dx = p.x - pointer.x
    const dy = p.y - pointer.y
    const dist = Math.hypot(dx, dy)
    if (dist < 260 && dist > 0.001) {
      const force = (1 - dist / 260) * 7
      p.vx += (dx / dist) * force
      p.vy += (dy / dist) * force
    }
  }
}

function onVisibility() {
  if (document.hidden) stop()
  else start()
}

function onBlur() {
  pointer.active = false
}

onMounted(() => {
  resize()
  sprite = createSprite()
  if (reduced) {
    step(1)
    draw()
  } else {
    start()
  }
  window.addEventListener('resize', onResize)
  window.addEventListener('pointermove', onPointerMove, { passive: true })
  window.addEventListener('pointerdown', onPointerDown, { passive: true })
  window.addEventListener('blur', onBlur)
  document.addEventListener('visibilitychange', onVisibility)
})

onBeforeUnmount(() => {
  stop()
  window.clearTimeout(resizeTimer)
  window.removeEventListener('resize', onResize)
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerdown', onPointerDown)
  window.removeEventListener('blur', onBlur)
  document.removeEventListener('visibilitychange', onVisibility)
})
</script>

<template>
  <canvas ref="canvasRef" class="mist-canvas" aria-hidden="true"></canvas>
</template>

<style scoped>
.mist-canvas {
  display: block;
  width: 100%;
  height: 100%;
  pointer-events: none; /* 关键：让鼠标事件穿透，不然云雾纹丝不动 */
}
</style>
