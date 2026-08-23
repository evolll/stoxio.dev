import { readonly, shallowRef, watch, type Ref } from "vue";
import { portfolioApi } from "@/lib/services";
import type { PortfolioPerformance, PortfolioPerformanceWindow } from "@/lib/types";

export function usePortfolioPerformance(displayCurrency: Readonly<Ref<string>>) {
    const selectedWindow = shallowRef<PortfolioPerformanceWindow>("ONE_YEAR");
    const result = shallowRef<PortfolioPerformance | null>(null);
    const loading = shallowRef(false);
    const failed = shallowRef(false);

    watch(
        [selectedWindow, displayCurrency],
        async ([window], _, onCleanup) => {
            const controller = new AbortController();
            onCleanup(() => controller.abort());
            loading.value = true;
            failed.value = false;
            try {
                result.value = await portfolioApi.performance(window, controller.signal);
            } catch {
                if (!controller.signal.aborted) {
                    result.value = null;
                    failed.value = true;
                }
            } finally {
                if (!controller.signal.aborted) {
                    loading.value = false;
                }
            }
        },
        { immediate: true },
    );

    function selectWindow(window: PortfolioPerformanceWindow) {
        selectedWindow.value = window;
    }

    return {
        selectedWindow: readonly(selectedWindow),
        result: readonly(result),
        loading: readonly(loading),
        failed: readonly(failed),
        selectWindow,
    };
}
