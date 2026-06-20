<script setup lang="ts">
// Account activation landing page. Reads the token from the URL query, posts it to activate the
// account, and shows the outcome with a path back to sign in.
import {onMounted, ref} from 'vue'
import {useI18n} from 'vue-i18n'
import {useRoute, useRouter} from 'vue-router'
import {Check, Loader2, TrendingUp, X} from 'lucide-vue-next'
import {Button} from '@/components/ui/button'
import {Card, CardContent, CardDescription, CardHeader, CardTitle,} from '@/components/ui/card'
import {authApi} from '@/lib/services'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const status = ref<'loading' | 'success' | 'error'>('loading')

onMounted(async () => {
  const token = route.query.token as string | undefined
  if (!token) {
    status.value = 'error'
    return
  }
  try {
    await authApi.activate({ token })
    status.value = 'success'
  } catch {
    status.value = 'error'
  }
})

function goToLogin() {
  router.push({ name: 'login' })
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
      </div>

      <Card>
        <CardHeader>
          <CardTitle>{{ t('route.activate') }}</CardTitle>
          <CardDescription v-if="status === 'loading'">{{ t('auth.activating') }}</CardDescription>
        </CardHeader>
        <CardContent>
          <div class="flex flex-col items-center gap-3 py-2 text-center">
            <div v-if="status === 'loading'" class="flex size-12 items-center justify-center rounded-full bg-muted text-muted-foreground">
              <Loader2 class="size-6 animate-spin" />
            </div>
            <template v-else-if="status === 'success'">
              <div class="flex size-12 items-center justify-center rounded-full bg-green-100 text-green-600">
                <Check class="size-6" />
              </div>
              <p class="text-base font-medium">{{ t('auth.activateSuccess') }}</p>
              <p class="text-sm text-muted-foreground">{{ t('auth.activateSuccessHint') }}</p>
            </template>
            <template v-else>
              <div class="flex size-12 items-center justify-center rounded-full bg-destructive/10 text-destructive">
                <X class="size-6" />
              </div>
              <p class="text-base font-medium">{{ t('auth.activateFailed') }}</p>
              <p class="text-sm text-muted-foreground">{{ t('auth.activateFailedHint') }}</p>
            </template>
            <Button v-if="status !== 'loading'" class="mt-2 w-full" @click="goToLogin">
              {{ t('auth.goToLogin') }}
            </Button>
          </div>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
