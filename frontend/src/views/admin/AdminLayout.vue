<script setup lang="ts">
// Admin backoffice shell: sidebar-based navigation, separate from the main app.
import {computed} from 'vue'
import {useI18n} from 'vue-i18n'
import {RouterLink, RouterView, useRoute, useRouter} from 'vue-router'
import {
    ArrowLeft,
    ArrowUpDown,
    Bot,
    Check,
    Database,
    Languages,
    LayoutGrid,
    LogOut,
    Megaphone,
    MessageSquare,
    Moon,
    Settings,
    Shield,
    Sun,
    Ticket,
    UserCog,
    Users,
} from 'lucide-vue-next'
import {usePrefsStore} from '@/stores/prefs'
import {useAuthStore} from '@/stores/auth'
import type {AppLocale} from '@/i18n'
import {Button} from '@/components/ui/button'
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuLabel,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const prefs = usePrefsStore()
const auth = useAuthStore()

const navItems = [
  { name: 'admin-overview', labelKey: 'admin.overview', icon: LayoutGrid },
  { name: 'admin-users', labelKey: 'admin.users', icon: Users },
  { name: 'admin-config', labelKey: 'admin.config', icon: Settings },
  { name: 'admin-invitation-codes', labelKey: 'admin.invitationCodes', icon: Ticket },
  { name: 'admin-announcements', labelKey: 'admin.announcements', icon: Megaphone },
  { name: 'admin-models', labelKey: 'admin.models', icon: Bot },
  { name: 'admin-conversations', labelKey: 'admin.conversations', icon: MessageSquare },
  { name: 'admin-collection', labelKey: 'admin.collection', icon: Database },
  { name: 'admin-data', labelKey: 'admin.data', icon: Database },
]

const pageTitle = computed(() => {
  const current = navItems.find((item) => item.name === route.name)
  return current ? t(current.labelKey) : t('admin.title')
})

const localeOptions: { value: AppLocale; label: string }[] = [
  { value: 'en', label: 'English' },
  { value: 'zh-Hans', label: '简体中文' },
]

function logout() {
  auth.logout()
  router.push({ name: 'login' })
}
</script>

<template>
  <div class="flex min-h-screen bg-background text-foreground">
    <!-- Sidebar -->
    <aside class="sticky top-0 flex h-screen w-56 shrink-0 flex-col border-r border-border/50 bg-sidebar">
      <!-- Sidebar header -->
      <div class="flex h-14 items-center gap-2 border-b border-border/50 px-4">
        <div class="flex size-7 items-center justify-center rounded-lg bg-primary text-primary-foreground">
          <Shield class="size-4" />
        </div>
        <span class="font-semibold tracking-tight">{{ t('admin.title') }}</span>
      </div>

      <!-- Nav items -->
      <nav class="flex-1 space-y-0.5 p-2">
        <RouterLink
          v-for="item in navItems"
          :key="item.name"
          :to="{ name: item.name }"
          class="flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
          active-class="bg-sidebar-accent text-sidebar-accent-foreground"
        >
          <component :is="item.icon" class="size-4" />
          <span>{{ t(item.labelKey) }}</span>
        </RouterLink>
      </nav>

      <!-- Sidebar footer -->
      <div class="border-t border-border/50 p-2 space-y-1">
        <RouterLink
          :to="{ name: 'agent' }"
          class="flex items-center gap-2.5 rounded-md px-3 py-2 text-sm font-medium text-sidebar-foreground/70 transition-colors hover:bg-sidebar-accent hover:text-sidebar-accent-foreground"
        >
          <ArrowLeft class="size-4" />
          <span>{{ t('admin.backToApp') }}</span>
        </RouterLink>
      </div>
    </aside>

    <!-- Main content area -->
    <div class="flex flex-1 flex-col">
      <!-- Top bar -->
      <header class="sticky top-0 z-20 flex h-14 items-center justify-between border-b border-border/50 bg-background/80 px-6 backdrop-blur-sm">
        <h1 class="text-lg font-semibold tracking-tight">
          {{ pageTitle }}
        </h1>
        <div class="flex items-center gap-1">
          <DropdownMenu>
            <DropdownMenuTrigger as-child>
              <Button variant="ghost" size="icon-sm" :aria-label="t('nav.settings')">
                <Settings class="size-4" />
              </Button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" class="w-48">
              <DropdownMenuLabel>{{ t('common.language') }}</DropdownMenuLabel>
              <DropdownMenuItem
                v-for="opt in localeOptions"
                :key="opt.value"
                @select="prefs.setLocale(opt.value)"
              >
                <Check class="size-4" :class="prefs.locale === opt.value ? 'opacity-100' : 'opacity-0'" />
                <Languages class="size-4" />
                {{ opt.label }}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuLabel>{{ t('common.theme') }}</DropdownMenuLabel>
              <DropdownMenuItem @select="prefs.toggleTrend()">
                <ArrowUpDown class="size-4" />
                {{ prefs.trendStyle === 'red-up' ? t('common.trendRedUp') : t('common.trendGreenUp') }}
              </DropdownMenuItem>
              <DropdownMenuItem @select="prefs.toggleDark()">
                <Moon v-if="!prefs.darkMode" class="size-4" />
                <Sun v-else class="size-4" />
                {{ t('common.toggleTheme') }}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuItem @select="router.push({ name: 'settings' })">
                <UserCog class="size-4" />
                {{ t('nav.settings') }}
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuItem @select="logout" variant="destructive">
                <LogOut class="size-4" />
                {{ t('nav.logout') }}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>
      </header>

      <!-- Page content -->
      <main class="flex-1 p-6">
        <RouterView />
      </main>
    </div>
  </div>
</template>
