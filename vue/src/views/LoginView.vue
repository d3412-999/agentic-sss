<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '../components/Icon.vue'
import GeoParticles from '../components/GeoParticles.vue'
import { api } from '../api/endpoints'
import { saveLogin, setMe } from '../stores/session'
import { theme, themeName, toggleTheme } from '../stores/theme'
import { toast } from '../stores/toast'

const router = useRouter()
const route = useRoute()

const role = ref('STUDENT')
const form = reactive({ username: '', password: '' })
const showPassword = ref(false)
const loading = ref(false)
const error = ref('')

const backend = ref('checking')
const health = ref(null)

const ROLES = [
  { key: 'STUDENT', label: '学生', hint: '选题 · 提交 · 查成绩', tone: 'blue' },
  { key: 'TEACHER', label: '教师', hint: '开课 · 出题 · 评分', tone: 'teal' },
  { key: 'ADMIN', label: '管理员', hint: '教师账号 · 权限管理', tone: 'yellow' },
]

const DEMO = [
  { role: 'STUDENT', username: '2023010101', name: '张三' },
  { role: 'STUDENT', username: '2023010102', name: '李四' },
  { role: 'TEACHER', username: 'T2019008', name: '李文博' },
  { role: 'TEACHER', username: 'T2019009', name: '周敏' },
  { role: 'ADMIN', username: 'admin', name: '系统管理员' },
]

const demoList = computed(() => DEMO.filter((d) => d.role === role.value))
const activeRole = computed(() => ROLES.find((r) => r.key === role.value))

const FEATURES = [
  { icon: 'target', title: '并发安全的选题', desc: '原子预占名额 + 唯一索引兜底，不会超选', tone: 'blue' },
  { icon: 'wand', title: 'AI 源码与报告评审', desc: '异步任务队列，结果直接参与算分', tone: 'yellow' },
  { icon: 'chart', title: '可解释的成绩构成', desc: '答辩 / 源码 / 报告三维加权，留痕可审计', tone: 'teal' },
  { icon: 'shield', title: 'JWT + 幂等写操作', desc: '令牌可即时失效，关键写接口防重复提交', tone: 'red' },
]

onMounted(async () => {
  try {
    health.value = await api.health()
    backend.value = 'up'
  } catch {
    backend.value = 'down'
  }
})

function useDemo(account) {
  form.username = account.username
  form.password = '123456'
  error.value = ''
}

async function submit() {
  error.value = ''
  if (!form.username.trim() || !form.password) {
    error.value = '请输入学号 / 工号与密码'
    return
  }
  loading.value = true
  try {
    const data = await api.login({
      username: form.username.trim(),
      password: form.password,
      role: role.value,
    })
    saveLogin(data)
    try {
      setMe(await api.me())
    } catch {
      // me 失败不影响登录流程
    }
    toast.ok('登录成功', `欢迎回来，${data?.user?.name || data?.user?.username || ''}`)
    // 管理员只有「教师账号」一个页面，忽略历史 redirect，避免落到教师端 / 学生端
    const redirect = data?.user?.role === 'ADMIN'
      ? '/admin/teachers'
      : typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.push(redirect)
  } catch (err) {
    const fields = err?.data?.errors
    error.value = Array.isArray(fields) && fields.length
      ? fields.map((f) => f.message).join('；')
      : err.message || '登录失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth">
    <aside class="auth__aside">
      <div class="auth__art">
        <svg viewBox="0 0 560 560" fill="none" aria-hidden="true">
            <path d="M88.5 440.7A250 250 0 0 1 365.5 45.1" stroke="#d93822" stroke-width="20" stroke-linecap="round" />
            <path d="M261.3 493.2A214 214 0 0 1 104.7 157.3" stroke="#f0eee9" stroke-width="20" stroke-linecap="round" />
            <path d="M455.3 310.9A178 178 0 0 1 143.6 394.4" stroke="#002fa7" stroke-width="20" stroke-linecap="round" />
            <path d="M140.2 255.3A142 142 0 0 1 388.8 188.7" stroke="#1f7a6b" stroke-width="20" stroke-linecap="round" />
            <path d="M333.0 188.2A106 106 0 0 1 333.0 371.8" stroke="#f7c948" stroke-width="20" stroke-linecap="round" />
            <path d="M211.1 292.2A70 70 0 0 1 303.9 214.2" stroke="#d93822" stroke-width="20" stroke-linecap="round" />
            <circle cx="280" cy="280" r="32" stroke="#f0eee9" stroke-width="14" />
            <circle cx="280" cy="280" r="9" fill="#f7c948" />
          </svg>
      </div>

      <div class="auth__top">
        <span class="brand-mark">
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 3.5a8.5 8.5 0 0 1 8.5 8.5" stroke="#d93822" stroke-width="3.2" stroke-linecap="round" />
            <path d="M20.5 12a8.5 8.5 0 0 1-8.5 8.5" stroke="#f7c948" stroke-width="3.2" stroke-linecap="round" />
            <path d="M12 20.5A8.5 8.5 0 0 1 3.5 12" stroke="#1f7a6b" stroke-width="3.2" stroke-linecap="round" />
            <path d="M3.5 12A8.5 8.5 0 0 1 12 3.5" stroke="#002fa7" stroke-width="3.2" stroke-linecap="round" />
            <circle cx="12" cy="12" r="2.6" fill="#10182b" />
          </svg>
        </span>
        <div class="sidebar__brand-text">
          <strong>智能答辩与评分</strong>
          <span>agentic-sss</span>
        </div>
        <button
          class="btn btn--ghost btn--sm"
          style="margin-left: auto"
          data-tip="切换主题"
          @click="toggleTheme"
        >
          <Icon :name="theme.mode === 'navy' ? 'moon' : theme.mode === 'amber' ? 'spark' : 'sun'" :size="15" />
          <span>{{ themeName() }}</span>
        </button>
      </div>

      <h1 class="auth__headline">
        把课程设计<br />
        从<em>收作业</em>变成一次<br />
        可解释的评审
      </h1>
      <p class="auth__sub">
        《面向对象程序设计课程设计》全流程支撑：教师开课出题，学生选题提交源码与报告，
        AI 完成静态与语义评审，成绩按答辩 / 源码 / 报告三维加权发布，每一步都可追溯。
      </p>

      <div class="auth__features">
        <div v-for="f in FEATURES" :key="f.title" class="auth__feature" :class="`tone-${f.tone}`">
          <span class="auth__feature-icon"><Icon :name="f.icon" :size="16" /></span>
          <div>
            <strong>{{ f.title }}</strong>
            <span>{{ f.desc }}</span>
          </div>
        </div>
      </div>

      <div class="auth__foot">
        Spring Boot 3 · Vue 3 · FastAPI · MySQL 8 · Redis 7
      </div>
    </aside>

    <section class="auth__panel">
      <GeoParticles full :count="12" />

      <div class="auth-box">
        <h2>登录</h2>
        <p class="auth-box__sub">先选身份，再填账号 —— {{ activeRole.hint }}</p>

        <div class="role-tabs">
          <button
            v-for="r in ROLES"
            :key="r.key"
            type="button"
            :class="[`tone-${r.tone}`, { 'is-active': role === r.key }]"
            @click="role = r.key"
          >
            {{ r.label }}
            <span>{{ r.hint }}</span>
          </button>
        </div>

        <div class="auth-status" :class="backend === 'up' ? 'auth-status--ok' : backend === 'down' ? 'auth-status--bad' : ''" style="margin: 0 0 16px">
          <span v-if="backend === 'up'" class="dot-live" />
          <span v-else-if="backend === 'down'" class="pill__dot" />
          <span v-else class="spinner" />
          <span v-if="backend === 'up'">后端已连接 · {{ health?.app }} · {{ health?.status }}</span>
          <span v-else-if="backend === 'down'">
            后端未连通。请先启动 Spring Boot（默认 8081），并确认 vue/.env 的 VITE_API_TARGET 指向正确端口。
          </span>
          <span v-else>正在探测后端…</span>
        </div>

        <form class="auth-form" @submit.prevent="submit">
          <div class="field">
            <label for="username">学号 / 工号</label>
            <input
              id="username"
              v-model="form.username"
              class="input"
              autocomplete="username"
              :placeholder="role === 'STUDENT' ? '例如 2023010101' : role === 'TEACHER' ? '例如 T2019008' : '例如 admin'"
            />
          </div>

          <div class="field">
            <label for="password">密码</label>
            <div style="position: relative">
              <input
                id="password"
                v-model="form.password"
                class="input"
                :type="showPassword ? 'text' : 'password'"
                autocomplete="current-password"
                placeholder="演示账号统一密码 123456"
                style="padding-right: 44px"
              />
              <button
                type="button"
                class="btn btn--icon"
                style="position: absolute; right: 3px; top: 1px"
                :data-tip="showPassword ? '隐藏密码' : '显示密码'"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword"
              >
                <Icon name="eye" :size="16" />
              </button>
            </div>
          </div>

          <div v-if="error" class="alert alert--danger">
            <Icon name="alert" :size="15" style="flex: none; margin-top: 2px" />
            <span>{{ error }}</span>
          </div>

          <button class="btn btn--primary btn--block" type="submit" :disabled="loading" style="height: 42px">
            <span v-if="loading" class="spinner" />
            {{ loading ? '正在登录…' : `以${activeRole.label}身份登录` }}
            <Icon v-if="!loading" name="arrow-right" :size="15" />
          </button>
        </form>

        <div style="margin-top: 22px">
          <div class="row small dim">
            <span>演示账号（密码 123456）</span>
            <span class="spacer" />
            <span>点击自动填充</span>
          </div>
          <div class="demo-grid">
            <button v-for="d in demoList" :key="d.username" class="demo-chip" type="button" @click="useDemo(d)">
              <Icon name="users" :size="13" />
              <span><strong>{{ d.username }}</strong> · {{ d.name }}</span>
            </button>
          </div>
        </div>

        <p class="small dim" style="margin-top: 20px">
          登录即表示你了解：演示数据与默认口令仅用于本地开发环境。
        </p>
      </div>
    </section>
  </div>
</template>
