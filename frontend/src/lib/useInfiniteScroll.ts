import { onBeforeUnmount, ref, type Ref, watch } from "vue";

/**
 * Drives scroll/load-more paging via an IntersectionObserver on a sentinel element placed at the
 * end of a list. When the sentinel scrolls into view and there is more to load, [onLoadMore] runs.
 *
 * The caller owns the data and the page cursor; this composable only decides when to ask for the
 * next page and serializes those asks (no overlapping loads). Wire [sentinel] to a ref on the
 * trailing element, keep [hasMore] in sync with whether the last page was full, and reset the
 * cursor yourself when the query changes.
 */
export interface UseInfiniteScrollOptions {
    /** Element observed at the end of the list; the next page loads when it becomes visible. */
    sentinel: Ref<HTMLElement | null>;
    /** Whether more results may exist. When false, the observer stops asking. */
    hasMore: Ref<boolean>;
    /** Loads the next page. May be async; overlapping calls are prevented. */
    onLoadMore: () => void | Promise<void>;
    /** Root scroll container; defaults to the viewport when omitted. */
    root?: Ref<HTMLElement | null>;
    /** Margin around the root that expands the trigger area, e.g. "200px". */
    rootMargin?: string;
}

export function useInfiniteScroll(options: UseInfiniteScrollOptions) {
    const { sentinel, hasMore, onLoadMore, root, rootMargin = "200px" } = options;
    const loading = ref(false);
    let observer: IntersectionObserver | null = null;

    async function trigger() {
        if (loading.value || !hasMore.value) {
            return;
        }
        loading.value = true;
        try {
            await onLoadMore();
        } finally {
            loading.value = false;
        }
    }

    function disconnect() {
        observer?.disconnect();
        observer = null;
    }

    function observe() {
        disconnect();
        const target = sentinel.value;
        if (!target) {
            return;
        }
        observer = new IntersectionObserver(
            (entries) => {
                if (entries.some((e) => e.isIntersecting)) {
                    trigger();
                }
            },
            { root: root?.value ?? null, rootMargin },
        );
        observer.observe(target);
    }

    // Re-observe whenever the sentinel element is (re)mounted, e.g. after a v-if toggle.
    watch(sentinel, observe, { flush: "post" });

    onBeforeUnmount(disconnect);

    return { loading, observe, disconnect };
}
