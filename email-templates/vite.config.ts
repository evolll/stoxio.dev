import { defineConfig } from "vite";
import vue from "@vitejs/plugin-vue";

// vite-node needs the Vue plugin to compile the .vue email templates at build time. This package is
// intentionally separate from the frontend app so its vue-email tooling never touches the app bundle.
export default defineConfig({
    plugins: [vue()],
});
