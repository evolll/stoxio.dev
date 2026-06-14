<script setup lang="ts">
// Login + register. On success stores JWT in the auth store and redirects.
import { computed, nextTick, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { TrendingUp, Loader2, Check, X, AlertCircle } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { ApiError } from '@/lib/api'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const { t } = useI18n()

const mode = ref<'login' | 'register'>('login')
const status = ref<'idle' | 'loading' | 'success' | 'error'>('idle')
const errorMsg = ref('')
const fieldErrors = ref<Record<string, string>>({})

const loginForm = ref({ username: '', password: '' })
const registerForm = ref({ username: '', email: '', password: '' })

const loginButtonText = computed(() => {
  switch (status.value) {
    case 'loading': return t('auth.loggingIn')
    case 'success': return t('auth.loginSuccess')
    case 'error': return errorMsg.value
    default: return t('auth.login')
  }
})

const registerButtonText = computed(() => {
  switch (status.value) {
    case 'loading': return t('auth.registering')
    case 'success': return t('auth.registerSuccess')
    case 'error': return errorMsg.value
    default: return t('auth.createAccount')
  }
})

function clearFieldError(field: string) {
  delete fieldErrors.value[field]
}

async function redirectAfterAuth() {
  const target = route.query.redirect as string | undefined
  try {
    if (target) {
      await router.push(target)
    } else {
      await router.push({ name: 'agent' })
    }
  } catch {
    window.location.href = target || '/'
  }
}

async function submitLogin() {
  fieldErrors.value = {}
  errorMsg.value = ''
  status.value = 'loading'
  try {
    await auth.login({ ...loginForm.value })
    status.value = 'success'
    await nextTick()
    await redirectAfterAuth()
  } catch {
    errorMsg.value = t('auth.usernameOrPasswordError')
    fieldErrors.value = { username: t('auth.usernameOrPasswordError'), password: t('auth.usernameOrPasswordError') }
    status.value = 'error'
    setTimeout(() => { status.value = 'idle' }, 2000)
  }
}

async function submitRegister() {
  fieldErrors.value = {}
  errorMsg.value = ''
  status.value = 'loading'
  try {
    // Register returns a UserVo without a token, so log in right after to obtain one.
    await auth.register({ ...registerForm.value })
    await auth.login({
      username: registerForm.value.username,
      password: registerForm.value.password,
    })
    status.value = 'success'
    await nextTick()
    await redirectAfterAuth()
  } catch (e) {
    errorMsg.value = e instanceof ApiError ? e.message : t('auth.registerFailed')
    // Map specific API errors to fields when possible
    if (e instanceof ApiError) {
      const lower = e.message.toLowerCase()
      if (lower.includes('username')) fieldErrors.value.username = e.message
      else if (lower.includes('email')) fieldErrors.value.email = e.message
      else if (lower.includes('password')) fieldErrors.value.password = e.message
    }
    if (Object.keys(fieldErrors.value).length === 0) {
      fieldErrors.value = { username: errorMsg.value }
    }
    status.value = 'error'
    setTimeout(() => { status.value = 'idle' }, 2000)
  }
}
</script>

<template>
  <div class="flex min-h-screen items-center justify-center bg-background px-4">
    <div class="w-full max-w-sm">
      <div class="mb-8 flex flex-col items-center gap-2">
        <div class="flex size-12 items-center justify-center rounded-2xl bg-primary text-primary-foreground">
          <TrendingUp class="size-7" />
        </div>
        <h1 class="text-2xl font-semibold tracking-tight">{{ t('app.name') }}</h1>
        <p class="text-sm text-muted-foreground">{{ t('app.tagline') }}</p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>{{ t('auth.welcome') }}</CardTitle>
          <CardDescription>{{ t('auth.subtitle') }}</CardDescription>
        </CardHeader>
        <CardContent>
          <Tabs v-model="mode">
            <TabsList class="grid w-full grid-cols-2">
              <TabsTrigger value="login">{{ t('auth.login') }}</TabsTrigger>
              <TabsTrigger value="register">{{ t('auth.register') }}</TabsTrigger>
            </TabsList>

            <TabsContent value="login">
              <form class="mt-2 space-y-3" @submit.prevent="submitLogin">
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="login-user">{{ t('auth.username') }}</label>
                  <Input id="login-user" v-model="loginForm.username" :placeholder="t('auth.usernamePlaceholder')" autocomplete="username" :aria-invalid="!!fieldErrors.username" @focus="clearFieldError('username')" />
                  <p v-if="fieldErrors.username" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.username }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="login-pass">{{ t('auth.password') }}</label>
                  <Input id="login-pass" v-model="loginForm.password" type="password" :placeholder="t('auth.passwordPlaceholder')" autocomplete="current-password" :aria-invalid="!!fieldErrors.password" @focus="clearFieldError('password')" />
                  <p v-if="fieldErrors.password" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.password }}
                  </p>
                </div>
                <Button type="submit" class="w-full" :disabled="status !== 'idle'"
                  :class="{ 'bg-green-600 hover:bg-green-600': status === 'success', 'bg-destructive hover:bg-destructive': status === 'error' }">
                  <Loader2 v-if="status === 'loading'" class="size-4 animate-spin" />
                  <Check v-else-if="status === 'success'" class="size-4" />
                  <X v-else-if="status === 'error'" class="size-4" />
                  {{ loginButtonText }}
                </Button>
              </form>
            </TabsContent>

            <TabsContent value="register">
              <form class="mt-2 space-y-3" @submit.prevent="submitRegister">
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-user">{{ t('auth.username') }}</label>
                  <Input id="reg-user" v-model="registerForm.username" :placeholder="t('auth.usernamePlaceholder')" autocomplete="username" :aria-invalid="!!fieldErrors.username" @focus="clearFieldError('username')" />
                  <p v-if="fieldErrors.username" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.username }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-email">{{ t('auth.email') }}</label>
                  <Input id="reg-email" v-model="registerForm.email" type="email" :placeholder="t('auth.emailPlaceholder')" autocomplete="email" :aria-invalid="!!fieldErrors.email" @focus="clearFieldError('email')" />
                  <p v-if="fieldErrors.email" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.email }}
                  </p>
                </div>
                <div class="space-y-1.5">
                  <label class="text-sm font-medium" for="reg-pass">{{ t('auth.password') }}</label>
                  <Input id="reg-pass" v-model="registerForm.password" type="password" :placeholder="t('auth.passwordPlaceholder')" autocomplete="new-password" :aria-invalid="!!fieldErrors.password" @focus="clearFieldError('password')" />
                  <p v-if="fieldErrors.password" class="flex items-center gap-1 text-xs text-destructive">
                    <AlertCircle class="size-3" />{{ fieldErrors.password }}
                  </p>
                </div>
                <Button type="submit" class="w-full" :disabled="status !== 'idle'"
                  :class="{ 'bg-green-600 hover:bg-green-600': status === 'success', 'bg-destructive hover:bg-destructive': status === 'error' }">
                  <Loader2 v-if="status === 'loading'" class="size-4 animate-spin" />
                  <Check v-else-if="status === 'success'" class="size-4" />
                  <X v-else-if="status === 'error'" class="size-4" />
                  {{ registerButtonText }}
                </Button>
              </form>
            </TabsContent>
          </Tabs>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
