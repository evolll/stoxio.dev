import { createApp } from "vue";
import { createPinia } from "pinia";
import App from "./App.vue";
import router from "./router";
import i18n from "./i18n";
import { usePrefsStore } from "./stores/prefs";
import { useAuthStore } from "./stores/auth";
import "./assets/index.css";

const app = createApp(App);
const pinia = createPinia();

app.use(pinia);
app.use(router);
app.use(i18n);

// Apply persisted theme preferences before mount.
usePrefsStore().init();

// Best-effort: refresh the cached identity/role from the server when a token exists.
useAuthStore()
    .refreshUser()
    .catch(() => {
        /* ignore; persisted identity is used as a fallback */
    });

app.mount("#app");
