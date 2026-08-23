import { defineStore } from "pinia";
import { computed, ref } from "vue";
import { authApi, userApi } from "@/lib/services";
import { getStoredToken, setStoredToken } from "@/lib/api";
import { userEventStream } from "@/lib/services/events.service";
import type { AuthResult, LoginRequest, RegisterRequest, UserRole, UserVo } from "@/lib/types";

const USER_KEY = "stoxio_user";

interface StoredUser {
    userId: number;
    username: string;
    role: UserRole;
}

function loadUser(): StoredUser | null {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) {
        return null;
    }
    try {
        return JSON.parse(raw) as StoredUser;
    } catch {
        return null;
    }
}

export const useAuthStore = defineStore("auth", () => {
    const token = ref<string | null>(getStoredToken());
    const user = ref<StoredUser | null>(loadUser());
    const ready = ref(false);

    const isAuthenticated = computed(() => !!token.value);
    const isAdmin = computed(() => user.value?.role === "ADMIN");

    // Verify the stored token on app startup so shell chrome (AskBar / navbar)
    // never flashes on public pages while an expired token is still in localStorage.
    async function init() {
        if (token.value) {
            try {
                await userApi.me();
            } catch {
                token.value = null;
                user.value = null;
                setStoredToken(null);
                localStorage.removeItem(USER_KEY);
            }
        }
        ready.value = true;
    }

    // Persist identity from the login response, capturing the role for the
    // router guard and admin nav so they survive a page refresh.
    function persist(result: AuthResult) {
        token.value = result.token;
        user.value = { userId: result.userId, username: result.username, role: result.role };
        setStoredToken(result.token);
        localStorage.setItem(USER_KEY, JSON.stringify(user.value));
    }

    async function login(body: LoginRequest) {
        const result = await authApi.login(body);
        persist(result);
        return result;
    }

    // Register returns a UserVo without a token; the caller logs in afterwards.
    async function register(body: RegisterRequest): Promise<UserVo> {
        return authApi.register(body);
    }

    // Refresh the cached role/identity from the server (keeps it in sync).
    async function refreshUser() {
        if (!token.value) {
            return;
        }
        const me = await userApi.me();
        user.value = { userId: me.userId, username: me.username, role: me.role };
        localStorage.setItem(USER_KEY, JSON.stringify(user.value));
    }

    function logout() {
        token.value = null;
        user.value = null;
        setStoredToken(null);
        localStorage.removeItem(USER_KEY);
        // Tear down the per-user event stream so it does not keep reconnecting unauthenticated.
        userEventStream.stop();
        // Clear cached notifications so the next user never sees the previous user's feed. Imported
        // lazily to avoid a store-init cycle (the notifications store pulls in API services).
        import("@/stores/notifications").then((m) => m.useNotificationsStore().reset());
    }

    return { token, user, ready, isAuthenticated, isAdmin, init, login, register, refreshUser, logout };
});
