import { createRouter, createWebHistory, type RouteRecordRaw } from "vue-router";
import { useAuthStore } from "@/stores/auth";
import i18n from "@/i18n";

const routes: RouteRecordRaw[] = [
    {
        path: "/login",
        name: "login",
        component: () => import("@/views/LoginView.vue"),
        meta: { public: true, hideShell: true, titleKey: "route.login" },
    },
    {
        path: "/activate",
        name: "activate",
        component: () => import("@/views/ActivateView.vue"),
        meta: { public: true, hideShell: true, titleKey: "route.activate" },
    },
    {
        path: "/legal/:documentKey",
        name: "legal-document",
        component: () => import("@/views/LegalDocumentView.vue"),
        meta: { public: true, hideShell: true, titleKey: "route.legal" },
    },
    {
        path: "/",
        name: "agent",
        component: () => import("@/views/AgentChatView.vue"),
        meta: { agent: true, titleKey: "route.agent" },
    },
    {
        path: "/conversations/:conversationId",
        name: "agent-conversation",
        component: () => import("@/views/AgentChatView.vue"),
        meta: { agent: true, titleKey: "route.agent" },
    },
    {
        // Scheduled tasks page. Same agent-first shell as the chat view, with the left column showing
        // the task list instead of conversations; the sidebar switcher toggles between the two routes.
        path: "/tasks",
        name: "tasks",
        component: () => import("@/views/TasksView.vue"),
        meta: { titleKey: "route.tasks" },
    },
    {
        // Portfolio detail page.
        path: "/portfolio",
        name: "portfolio",
        component: () => import("@/views/PortfolioView.vue"),
        meta: { titleKey: "route.portfolio" },
    },
    {
        path: "/portfolio/plans",
        name: "portfolio-plans",
        component: () => import("@/views/PortfolioPlansView.vue"),
        meta: { titleKey: "route.portfolioPlans" },
    },
    {
        path: "/recommendations",
        name: "recommendations",
        component: () => import("@/views/RecommendationsView.vue"),
        meta: { titleKey: "route.recommendations" },
    },
    {
        path: "/macro",
        name: "macro",
        component: () => import("@/views/MacroView.vue"),
        meta: { titleKey: "route.macro" },
    },
    {
        path: "/portfolio/trades",
        name: "portfolio-trades",
        component: () => import("@/views/TradeHistoryView.vue"),
        meta: { titleKey: "route.portfolioTrades" },
    },
    {
        // Instrument detail page (Robinhood-style).
        path: "/instrument/:instrumentId",
        name: "instrument",
        component: () => import("@/views/InstrumentView.vue"),
        props: true,
        meta: { titleKey: "route.instrument" },
    },
    {
        // Board detail page (trend + member stocks).
        path: "/board/:boardId",
        name: "board",
        component: () => import("@/views/BoardDetailView.vue"),
        props: true,
        meta: { titleKey: "route.board" },
    },
    {
        // News feed page.
        path: "/news",
        name: "news",
        component: () => import("@/views/NewsView.vue"),
        meta: { titleKey: "route.news" },
    },
    {
        // News detail page.
        path: "/news/:id",
        name: "news-detail",
        component: () => import("@/views/NewsDetailView.vue"),
        props: true,
        meta: { titleKey: "route.newsDetail" },
    },
    {
        // Personal settings center.
        path: "/settings",
        name: "settings",
        component: () => import("@/views/SettingsView.vue"),
        meta: { titleKey: "route.settings" },
    },
    {
        path: "/credits",
        name: "credits",
        component: () => import("@/views/CreditsView.vue"),
        meta: { titleKey: "route.credits" },
    },
    {
        // Legacy routes - redirect to agent view.
        path: "/dashboard",
        redirect: "/",
    },
    {
        path: "/market",
        redirect: "/",
    },
    {
        path: "/chat",
        redirect: "/",
    },
    {
        // Admin backoffice: sidebar shell, gated to ADMIN role.
        path: "/admin",
        component: () => import("@/views/admin/AdminLayout.vue"),
        meta: { admin: true, titleKey: "route.admin" },
        children: [
            { path: "", redirect: { name: "admin-overview" } },
            {
                path: "overview",
                name: "admin-overview",
                component: () => import("@/views/admin/OverviewView.vue"),
            },
            {
                path: "users",
                name: "admin-users",
                component: () => import("@/views/admin/UsersView.vue"),
            },
            {
                path: "users/:userId",
                name: "admin-user-detail",
                component: () => import("@/views/admin/UserDetailView.vue"),
            },
            {
                path: "users/:userId/holdings",
                name: "admin-user-holdings",
                component: () => import("@/views/admin/UserHoldingsView.vue"),
            },
            {
                path: "users/:userId/watchlist",
                name: "admin-user-watchlist",
                component: () => import("@/views/admin/UserWatchlistView.vue"),
            },
            {
                path: "users/:userId/memory",
                name: "admin-user-memory",
                component: () => import("@/views/admin/UserMemoryView.vue"),
            },
            {
                path: "users/:userId/conversations",
                name: "admin-user-conversations",
                component: () => import("@/views/admin/ConversationsView.vue"),
            },
            {
                path: "users/:userId/preferences",
                name: "admin-user-preferences",
                component: () => import("@/views/admin/UserPreferencesView.vue"),
            },
            {
                path: "config",
                name: "admin-config",
                component: () => import("@/views/admin/ConfigView.vue"),
            },
            {
                path: "invitation-codes",
                name: "admin-invitation-codes",
                component: () => import("@/views/admin/InvitationCodesView.vue"),
            },
            {
                path: "announcements",
                name: "admin-announcements",
                component: () => import("@/views/admin/AnnouncementsView.vue"),
            },
            {
                path: "models",
                name: "admin-models",
                component: () => import("@/views/admin/ModelsView.vue"),
            },
            {
                path: "conversations",
                name: "admin-conversations",
                component: () => import("@/views/admin/ConversationsView.vue"),
            },
            {
                path: "conversations/:id/messages",
                name: "admin-conversation-messages",
                component: () => import("@/views/admin/ConversationMessagesView.vue"),
            },
            {
                path: "source-health",
                name: "admin-source-health",
                component: () => import("@/views/admin/SourceHealthView.vue"),
            },
            {
                path: "jobs",
                name: "admin-jobs",
                component: () => import("@/views/admin/JobsView.vue"),
            },
            {
                path: "data",
                name: "admin-data",
                component: () => import("@/views/admin/DataView.vue"),
            },
            {
                path: "legal-documents",
                name: "admin-legal-documents",
                component: () => import("@/views/admin/LegalDocumentsView.vue"),
            },
            {
                path: "credits",
                name: "admin-credits",
                component: () => import("@/views/admin/CreditsView.vue"),
            },
        ],
    },
    { path: "/:pathMatch(.*)*", redirect: "/" },
];

const router = createRouter({
    history: createWebHistory(),
    routes,
});

router.beforeEach((to) => {
    const auth = useAuthStore();
    if (!to.meta.public && !auth.isAuthenticated) {
        return { name: "login", query: { redirect: to.fullPath } };
    }
    if (to.name === "login" && auth.isAuthenticated) {
        return { name: "agent" };
    }
    if (to.matched.some((r) => r.meta.admin) && !auth.isAdmin) {
        return { name: "agent" };
    }
    return true;
});

// Set the document title per route. The titleKey is an i18n key resolved against the active locale;
// the nearest matched route with a titleKey wins (so admin children inherit the admin title), and
// the app name is always the suffix. Falls back to the bare app name when no key is present.
router.afterEach((to) => {
    const appName = "Stoxio";
    const matched = [...to.matched].reverse().find((r) => r.meta.titleKey);
    const key = matched?.meta.titleKey as string | undefined;
    document.title = key ? `${i18n.global.t(key)} | ${appName}` : appName;
});

export default router;
