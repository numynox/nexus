<script lang="ts">
  import { onMount, tick } from "svelte";
  import {
    fetchReadArticlesForUser,
    getSession,
    markArticleAsReadForUser,
    fetchSimilarArticleGroups,
    fetchStarredArticleIdsForUser,
    starArticleForUser,
    unmarkArticlesAsReadForUser,
    unstarArticleForUser,
    recommendArticleForUser,
    unrecommendArticleForUser,
    type ReadArticleStatuses,
    type Recommendation,
  } from "../lib/data";
  import {
    getDensity,
    getFilters,
    getPreferences,
    getSeenArticles,
    getSortOrder,
    markManyAsSeen,
    setDensity,
    setSortOrder,
    unmarkManyAsSeen,
    type Density,
    type SeenArticleStatuses,
    type SortOrder,
  } from "../lib/storage";
  import {
    ArrowDownWideNarrow,
    ArrowUpWideNarrow,
    CheckCheck,
    ChevronDown,
    Keyboard,
    LayoutGrid,
    List,
    Layers,
    Megaphone,
    Star,
    Undo2,
  } from "lucide-svelte";
  import {
    DEFAULT_RECENT_DAYS,
    olderIds,
    recentDaysPhrase,
    type RecentDays,
  } from "../lib/recentWindow";
  import type { Article } from "../lib/types";
  import ArticleCard from "./ArticleCard.svelte";
  import NightOwl from "./NightOwl.svelte";

  interface Props {
    articles: Article[];
    onStatsChange?: (count: number) => void;
    /** The older articles joined the list, which now has this many unseen. */
    onExtend?: (count: number) => void;
    /** When true, only articles that have been marked read are shown */
    onlyRead?: boolean;
    /** When true, cards should not be dimmed/gray */
    noDim?: boolean;
    /** Re-fetch the feed; used by pull-to-refresh and the r shortcut. */
    onRefresh?: () => void | Promise<void>;
    /** When true, only starred articles are shown */
    onlyStarred?: boolean;
    /** Recommended articles, as loaded with the feed. */
    recommendations?: Recommendation[];
  }

  let {
    articles,
    onStatsChange,
    onExtend,
    onlyRead = false,
    noDim = false,
    onRefresh,
    onlyStarred = false,
    recommendations = [],
  }: Props = $props();

  let persistedReadArticles = $state<ReadArticleStatuses>({});
  let optimisticReadArticles = $state<ReadArticleStatuses>({});
  let readArticles = $derived.by(() => ({
    ...persistedReadArticles,
    ...optimisticReadArticles,
  }));
  let seenArticles = $state<SeenArticleStatuses>({});
  let userId = $state("");
  let searchQuery = $state("");
  let hideSeenArticles = $state(true);
  let autoMarkAsSeen = $state(true);
  let recentDays = $state<RecentDays>(DEFAULT_RECENT_DAYS);
  /** Asked for with the button at the end; a refresh starts without them. */
  let showOlder = $state(false);
  /** When this list was loaded: the recent days count back from here. */
  const loadedAt = Date.now();
  // Only render the list after initial storage/prefs are loaded to avoid
  // a flash of unfiltered articles on first paint.
  let initialized = $state(false);

  // Snapshot of read/seen state at page load. We use these snapshots
  // for filtering so articles marked as seen/read during the current
  // session are not immediately hidden — they will be hidden after
  // a page refresh. Live `readArticles`/`seenArticles` are still used
  // for counts and UI state.
  let initialSeenArticles = $state<SeenArticleStatuses>({});

  // Scroll handler to mark articles as seen
  let scrollHandler: (() => void) | null = null;
  // Track last scroll position so we only mark as seen when scrolling down
  let lastScrollY = 0;

  /**
   * Where the list actually becomes visible: below the sticky header, which
   * covers the top of it. An article that has gone behind the header is out of
   * sight, whatever the viewport edge underneath it says.
   */
  function readingAreaTop(): number {
    const raw = getComputedStyle(document.documentElement).getPropertyValue(
      "--noctua-header-height",
    );
    const parsed = Number.parseFloat(raw);
    return Number.isFinite(parsed) ? parsed : 0;
  }

  function setupScrollDetection() {
    if (scrollHandler) {
      window.removeEventListener("scroll", scrollHandler);
    }

    // Initialize lastScrollY to current scroll position to avoid marking
    // items immediately when setting up detection.
    lastScrollY = window.scrollY || window.pageYOffset || 0;

    scrollHandler = () => {
      const currentScrollY = window.scrollY || window.pageYOffset || 0;
      // Only proceed when scrolling down
      if (currentScrollY <= lastScrollY) {
        lastScrollY = currentScrollY;
        return;
      }

      const readingTop = readingAreaTop();

      // Check all article elements that are currently rendered
      const articleElements = document.querySelectorAll("[data-article-id]");
      articleElements.forEach((element) => {
        const rect = element.getBoundingClientRect();
        const articleId = element.getAttribute("data-article-id");

        // Mark as seen once the article has gone behind the header, and only
        // if it is still within half a viewport of it — that keeps items that
        // were jumped far past (a navigation, a flung scroll) unmarked.
        const bottom = rect.bottom;
        const viewportH =
          window.innerHeight || document.documentElement.clientHeight || 0;
        if (
          bottom < readingTop &&
          bottom > readingTop - 0.5 * viewportH &&
          articleId &&
          hasUnseenInCluster(articleId)
        ) {
          markClusterAsSeen(articleId);
        }
      });

      lastScrollY = currentScrollY;
    };

    window.addEventListener("scroll", scrollHandler, { passive: true });
  }

  function matchesQuery(article: Article): boolean {
    if (!searchQuery) return true;
    const query = searchQuery.toLowerCase();
    return (
      article.title.toLowerCase().includes(query) ||
      !!article.summary?.toLowerCase().includes(query) ||
      article.feed_name.toLowerCase().includes(query)
    );
  }

  // ── Recommendations ──────────────────────────────────────────────────────
  /** Live: article id → its recommendation, with this reader's own toggles. */
  let recommended = $state<Record<string, Recommendation>>({});

  $effect(() => {
    const byId: Record<string, Recommendation> = {};
    recommendations.forEach((recommendation) => {
      byId[recommendation.article.id] = recommendation;
    });
    recommended = byId;
  });

  /**
   * Recommended by someone else and unseen when the feed loaded: these lead
   * the feed, whichever section it is. Taken from the load, not the live map,
   * so recommending one yourself does not reshuffle the list. Once seen, it
   * is back to an ordinary, highlighted article on the next load.
   */
  let pinnedArticles = $derived.by(() => {
    if (!initialized || onlyRead || onlyStarred) return [];

    return recommendations
      .filter((recommendation) => recommendation.fromOthers)
      .map((recommendation) => recommendation.article)
      .filter((article) => !initialSeenArticles[article.id])
      .filter(matchesQuery);
  });

  let pinnedIds = $derived(new Set(pinnedArticles.map((article) => article.id)));

  /** "Anna and you" — who recommended it, others first; null if nobody did. */
  function recommendedBy(articleId: string): string | null {
    const recommendation = recommended[articleId];
    if (!recommendation || recommendation.recommenders.length === 0) {
      return null;
    }

    const names = recommendation.recommenders
      .filter((r) => r.userId !== userId)
      .map((r) => r.name);
    if (recommendation.mine) names.push("you");

    if (names.length <= 1) return names[0] ?? null;
    return `${names.slice(0, -1).join(", ")} and ${names[names.length - 1]}`;
  }

  let recommendToast = $state("");
  let recommendToastTimer: ReturnType<typeof setTimeout> | null = null;

  function showRecommendToast(message: string) {
    recommendToast = message;
    if (recommendToastTimer) clearTimeout(recommendToastTimer);
    recommendToastTimer = setTimeout(() => (recommendToast = ""), 3000);
  }

  /** Recommend to everyone, or withdraw one's own recommendation. */
  function toggleRecommend(article: Article) {
    if (!userId) return;

    const before = recommended;
    const current = recommended[article.id];
    const withdrawing = !!current?.mine;
    const next = { ...recommended };

    if (withdrawing) {
      const rest = current.recommenders.filter((r) => r.userId !== userId);
      if (rest.length === 0) {
        delete next[article.id];
      } else {
        next[article.id] = { ...current, recommenders: rest, mine: false };
      }
    } else {
      const me = { userId, name: "you", at: new Date().toISOString() };
      next[article.id] = current
        ? { ...current, recommenders: [...current.recommenders, me], mine: true }
        : {
            article,
            recommendedAt: me.at,
            recommenders: [me],
            mine: true,
            fromOthers: false,
          };
    }
    recommended = next;
    showRecommendToast(
      withdrawing ? "Recommendation withdrawn" : "Recommended to everyone",
    );

    const action = withdrawing
      ? unrecommendArticleForUser(userId, article.id)
      : recommendArticleForUser(userId, article.id);

    action.catch((error) => {
      console.warn("Failed to sync recommendation", error);
      // Put it back: the highlight should not claim what is not stored.
      recommended = before;
      showRecommendToast("Could not save the recommendation");
    });
  }

  /** What the filters let through, the older articles included. */
  let candidateArticles = $derived.by(() => {
    // If we haven't loaded storage/prefs yet, render nothing to avoid
    // briefly showing articles that will immediately be hidden.
    if (!initialized) return [];

    let result = articles;

    if (onlyStarred) {
      result = result.filter((a) => !!starredArticles[a.id]);
    } else if (onlyRead) {
      // keep only articles with a read status (either persisted or optimistic)
      result = result.filter((a) => !!readArticles[a.id]);
    } else {
      // Filter by read/seen status (hide articles that were read/seen at page load)
      if (hideSeenArticles) {
        result = result.filter((a) => !initialSeenArticles[a.id]);
      }
      // Pinned recommendations are drawn above the days, not twice.
      result = result.filter((a) => !pinnedIds.has(a.id));
    }

    // Filter by search query
    if (searchQuery) {
      result = result.filter(matchesQuery);
    }

    return result;
  });

  /**
   * Older than the feed goes back, and so left out of it until asked for: the
   * end, with the owl, comes after the recent days. A search looks through
   * everything, and the read and starred pages are not the feed.
   */
  let olderArticleIds = $derived.by(() => {
    if (onlyRead || onlyStarred || searchQuery) return new Set<string>();

    return olderIds(
      candidateArticles.map((article) => ({
        id: article.id,
        time: articleTime(article),
      })),
      similarGroups,
      recentDays,
      loadedAt,
    );
  });

  let filteredArticles = $derived(
    showOlder
      ? candidateArticles
      : candidateArticles.filter((article) => !olderArticleIds.has(article.id)),
  );

  let hiddenOlderCount = $derived(showOlder ? 0 : olderArticleIds.size);

  /**
   * Brings in the older articles and goes to the first of them: they land
   * above the end panel, which would otherwise stay where it is on screen.
   */
  async function revealOlder() {
    const before = new Set(navigableArticles.map((article) => article.id));
    showOlder = true;
    await tick();
    onExtend?.(displayedUnreadAndUnseenCount);

    const first = navigableArticles.find((article) => !before.has(article.id));
    const element =
      first && document.querySelector(`[data-article-id="${first.id}"]`);
    if (!element) return;

    // Clear of the sticky header and the day's heading under it.
    window.scrollTo(
      0,
      element.getBoundingClientRect().top +
        window.scrollY -
        readingAreaTop() -
        48,
    );
  }

  /** Everything drawn: pinned recommendations and the feed below them. */
  let shownCount = $derived(filteredArticles.length + pinnedArticles.length);

  let starredArticles = $state<Record<string, true>>({});

  /** article id → group key; articles with no twin map to themselves. */
  let similarGroups = $state<Record<string, string>>({});
  let expandedGroups = $state<Record<string, true>>({});

  function toggleGroup(groupKey: string) {
    const next = { ...expandedGroups };
    if (next[groupKey]) {
      delete next[groupKey];
    } else {
      next[groupKey] = true;
    }
    expandedGroups = next;
  }

  /**
   * article id → every article in its cluster, itself included.
   *
   * Only the leader of a cluster is rendered, so marking just the leader as
   * seen leaves the others unseen: on the next refresh one of them leads the
   * cluster and the same story is back. A cluster is one story here, so it is
   * seen or unseen as a whole.
   */
  let clusterMembers = $derived.by(() => {
    const byKey = new Map<string, string[]>();

    filteredArticles.forEach((article) => {
      const key = similarGroups[article.id] ?? article.id;
      const members = byKey.get(key);

      if (members) {
        members.push(article.id);
      } else {
        byKey.set(key, [article.id]);
      }
    });

    const byArticle: Record<string, string[]> = {};
    byKey.forEach((members) => {
      members.forEach((id) => (byArticle[id] = members));
    });

    return byArticle;
  });

  function clusterOf(articleId: string): string[] {
    return clusterMembers[articleId] ?? [articleId];
  }

  /**
   * Checked rather than just the article's own status, so a cluster whose
   * leader was marked before the grouping RPC answered still gets its
   * followers marked once it has.
   */
  function hasUnseenInCluster(articleId: string): boolean {
    return clusterOf(articleId).some((id) => !seenArticles[id]);
  }

  function markClusterAsSeen(articleId: string) {
    markManyAsSeen(clusterOf(articleId));
    seenArticles = getSeenArticles();
  }

  function toggleStar(articleId: string) {
    const isStarred = !!starredArticles[articleId];
    const next = { ...starredArticles };

    if (isStarred) {
      delete next[articleId];
    } else {
      next[articleId] = true;
    }
    starredArticles = next;

    if (!userId) return;

    const action = isStarred
      ? unstarArticleForUser(userId, articleId)
      : starArticleForUser(userId, articleId);

    action.catch((error) => {
      console.warn("Failed to sync star", error);
      // Put it back: the button should not lie about what is stored.
      const reverted = { ...starredArticles };
      if (isStarred) {
        reverted[articleId] = true;
      } else {
        delete reverted[articleId];
      }
      starredArticles = reverted;
    });
  }

  // ── Reading preferences, keyboard focus and undo ────────────────────────
  let density = $state<Density>("comfortable");
  let sortOrder = $state<SortOrder>("newest");
  let showShortcuts = $state(false);
  let focusedIndex = $state(-1);
  /** Articles the mark-all confirmation is waiting on, empty when it is shut. */
  let pendingMarkSeen = $state<string[]>([]);
  let markSeenDialog = $state<HTMLDialogElement | null>(null);
  /** Articles marked seen by the last bulk action, so it can be undone. */
  let undoable = $state<string[]>([]);
  let undoTimer: ReturnType<typeof setTimeout> | null = null;
  let refreshing = $state(false);

  function articleTime(article: Article): number {
    const value = article.published || article.updated;
    const parsed = value ? Date.parse(value) : NaN;
    return Number.isNaN(parsed) ? 0 : parsed;
  }

  let sortedArticles = $derived.by(() => {
    const result = [...filteredArticles];
    result.sort((a, b) =>
      sortOrder === "oldest"
        ? articleTime(a) - articleTime(b)
        : articleTime(b) - articleTime(a),
    );
    return result;
  });

  const DAY = 24 * 60 * 60 * 1000;

  /** "Today" / "Yesterday" / a weekday / a date — whatever orients fastest. */
  function dayLabel(timestamp: number): string {
    if (!timestamp) return "Undated";

    const date = new Date(timestamp);
    const startOfToday = new Date();
    startOfToday.setHours(0, 0, 0, 0);
    const diffDays = Math.floor((startOfToday.getTime() - date.getTime()) / DAY);

    if (date.getTime() >= startOfToday.getTime()) return "Today";
    if (diffDays < 1) return "Yesterday";
    if (diffDays < 6)
      return date.toLocaleDateString(undefined, { weekday: "long" });

    return date.toLocaleDateString(undefined, {
      day: "numeric",
      month: "long",
      year:
        date.getFullYear() === new Date().getFullYear() ? undefined : "numeric",
    });
  }

  /**
   * Date groups, with same-story articles collapsed inside them.
   *
   * The first article of a cluster in the current sort order leads; the rest
   * hang off it as `similar` and are shown when the cluster is expanded. The
   * flat index is kept alongside so j/k can walk the visible list, and only
   * leaders take an index — the keyboard should not stop on a hidden row.
   */
  let groupedArticles = $derived.by(() => {
    const groups: Array<{
      label: string;
      items: Array<{ article: Article; index: number; similar: Article[] }>;
    }> = [];

    const leaderFor = new Map<string, { article: Article; similar: Article[] }>();
    let visibleIndex = -1;

    if (pinnedArticles.length > 0) {
      groups.push({
        label: "Recommended",
        items: pinnedArticles.map((article) => ({
          article,
          index: ++visibleIndex,
          similar: [] as Article[],
        })),
      });
    }

    sortedArticles.forEach((article) => {
      const key = similarGroups[article.id] ?? article.id;
      const leader = leaderFor.get(key);

      if (leader) {
        leader.similar.push(article);
        return;
      }

      const label = dayLabel(articleTime(article));
      const entry = { article, index: ++visibleIndex, similar: [] as Article[] };
      leaderFor.set(key, entry);

      const current = groups[groups.length - 1];
      if (current && current.label === label) {
        current.items.push(entry);
      } else {
        groups.push({ label, items: [entry] });
      }
    });

    return groups;
  });

  /** What j/k and the shortcuts act on: leaders only, in display order. */
  let navigableArticles = $derived.by(() =>
    groupedArticles.flatMap((group) => group.items.map((item) => item.article)),
  );

  function toggleDensity() {
    density = density === "compact" ? "comfortable" : "compact";
    setDensity(density);
  }

  function toggleSortOrder() {
    sortOrder = sortOrder === "newest" ? "oldest" : "newest";
    setSortOrder(sortOrder);
    // The other order is a new list: start it at its top, as a search does,
    // instead of leaving the window at the same depth over other articles.
    window.scrollTo(0, 0);
  }

  function relativeTime(article: Article): string {
    const timestamp = articleTime(article);
    if (!timestamp) return "";

    const minutes = Math.round((Date.now() - timestamp) / 60000);
    if (minutes < 1) return "now";
    if (minutes < 60) return `${minutes}m`;
    if (minutes < 60 * 24) return `${Math.round(minutes / 60)}h`;
    return `${Math.round(minutes / (60 * 24))}d`;
  }

  // ── Mark everything visible as seen, with an undo ────────────────────────
  /**
   * Seen, not read: this clears the feed, and says nothing about what was
   * opened, so the read history and the statistics stay what they are.
   *
   * It is the one action here that touches every article at once, and the
   * toast that follows only lives for fifteen seconds. Confirm first; the undo
   * stays for the fifteen seconds after that.
   */
  function requestMarkAllSeen() {
    pendingMarkSeen = [...pinnedArticles, ...sortedArticles]
      .filter((article) => !seenArticles[article.id])
      .map((article) => article.id);
  }

  function confirmMarkAllSeen() {
    const ids = pendingMarkSeen;
    pendingMarkSeen = [];

    if (ids.length === 0) return;

    markManyAsSeen(ids);
    seenArticles = getSeenArticles();

    undoable = ids;
    if (undoTimer) clearTimeout(undoTimer);
    undoTimer = setTimeout(() => (undoable = []), 15000);
  }

  function cancelMarkAllSeen() {
    pendingMarkSeen = [];
  }

  $effect(() => {
    const dialog = markSeenDialog;
    if (!dialog) return;

    if (pendingMarkSeen.length > 0) {
      if (!dialog.open) dialog.showModal();
    } else if (dialog.open) {
      dialog.close();
    }
  });

  function undoMarkAllSeen() {
    const ids = undoable;
    if (ids.length === 0) return;

    undoable = [];
    if (undoTimer) clearTimeout(undoTimer);

    unmarkManyAsSeen(ids);
    seenArticles = getSeenArticles();
  }

  async function refresh() {
    if (!onRefresh || refreshing) return;
    refreshing = true;
    try {
      await onRefresh();
    } finally {
      refreshing = false;
    }
  }

  // ── Keyboard ─────────────────────────────────────────────────────────────
  function focusArticle(index: number) {
    const clamped = Math.max(0, Math.min(index, navigableArticles.length - 1));
    focusedIndex = clamped;

    const article = navigableArticles[clamped];
    if (!article) return;

    document
      .querySelector(`[data-article-id="${article.id}"]`)
      ?.scrollIntoView({ block: "center", behavior: "smooth" });
  }

  function openFocused() {
    const article = navigableArticles[focusedIndex];
    if (!article?.url) return;
    handleArticleClick(article.id);
    window.open(article.url, "_blank", "noopener");
  }

  function toggleReadFocused() {
    const article = navigableArticles[focusedIndex];
    if (!article) return;

    if (readArticles[article.id]) {
      const optimistic = { ...optimisticReadArticles };
      const persisted = { ...persistedReadArticles };
      delete optimistic[article.id];
      delete persisted[article.id];
      optimisticReadArticles = optimistic;
      persistedReadArticles = persisted;

      if (userId) {
        unmarkArticlesAsReadForUser(userId, [article.id]).catch(() => {});
      }
      return;
    }

    handleArticleClick(article.id);
  }

  function handleKeydown(event: KeyboardEvent) {
    // The confirmation dialog is modal; let it have the keyboard to itself.
    if (pendingMarkSeen.length > 0) return;

    const target = event.target as HTMLElement | null;
    const typing =
      target &&
      (target.tagName === "INPUT" ||
        target.tagName === "TEXTAREA" ||
        target.isContentEditable);

    if (typing || event.metaKey || event.ctrlKey || event.altKey) return;

    switch (event.key) {
      case "j":
        event.preventDefault();
        focusArticle(focusedIndex + 1);
        break;
      case "k":
        event.preventDefault();
        focusArticle(focusedIndex <= 0 ? 0 : focusedIndex - 1);
        break;
      case "o":
      case "Enter":
        if (focusedIndex >= 0) {
          event.preventDefault();
          openFocused();
        }
        break;
      case "m":
        if (focusedIndex >= 0) {
          event.preventDefault();
          toggleReadFocused();
        }
        break;
      case "s":
        if (focusedIndex >= 0) {
          event.preventDefault();
          const article = navigableArticles[focusedIndex];
          if (article) toggleStar(article.id);
        }
        break;
      case "n":
        if (focusedIndex >= 0) {
          event.preventDefault();
          const article = navigableArticles[focusedIndex];
          if (article) toggleRecommend(article);
        }
        break;
      case "a":
        event.preventDefault();
        if (!onlyRead && !onlyStarred) requestMarkAllSeen();
        break;
      case "u":
        event.preventDefault();
        undoMarkAllSeen();
        break;
      case "r":
        event.preventDefault();
        void refresh();
        break;
      case "?":
        event.preventDefault();
        showShortcuts = !showShortcuts;
        break;
      case "Escape":
        if (showShortcuts) {
          event.preventDefault();
          showShortcuts = false;
        }
        break;
    }
  }

  const SHORTCUTS: Array<[string, string]> = [
    ["j / k", "Next / previous article"],
    ["o or Enter", "Open the focused article"],
    ["m", "Toggle read on the focused article"],
    ["s", "Star the focused article"],
    ["n", "Recommend it to everyone, or withdraw that"],
    ["a", "Mark everything shown as seen"],
    ["u", "Undo that"],
    ["r", "Refresh"],
    ["?", "This list"],
  ];

  // ── Touch: overscroll past the end to refresh ───────────────────────────
  // At the top of the page this gesture belongs to the browser, which reloads
  // the whole document and loses the session with it. Past the last article
  // nothing else claims the drag, and "keep going once you are done" is the
  // more natural request anyway.
  let pullStartY = 0;
  let pullActive = false;
  let pullDistance = $state(0);

  const PULL_THRESHOLD = 80;

  function atPageEnd(): boolean {
    const doc = document.documentElement;
    const scrolled = window.scrollY || doc.scrollTop || 0;
    // Fractional pixels and a mobile browser's shifting chrome both land a
    // little short of the exact bottom.
    return scrolled + window.innerHeight >= doc.scrollHeight - 4;
  }

  function onTouchStart(event: TouchEvent) {
    pullActive = !!onRefresh && !refreshing && atPageEnd();
    pullStartY = event.touches[0].clientY;
    pullDistance = 0;
  }

  function onTouchMove(event: TouchEvent) {
    if (!pullActive) return;

    // A short list may not reach the end of the page until the drag has
    // already started; give up rather than refresh from halfway up.
    if (!atPageEnd()) {
      pullDistance = 0;
      pullActive = false;
      return;
    }

    const dy = pullStartY - event.touches[0].clientY;
    pullDistance = dy > 0 ? Math.min(dy, PULL_THRESHOLD * 1.5) : 0;
  }

  function onTouchEnd() {
    if (pullDistance >= PULL_THRESHOLD) void refresh();

    pullDistance = 0;
    pullActive = false;
  }

  let displayedUnreadAndUnseenCount = $derived.by(() => {
    if (onlyRead || onlyStarred) {
      // count read articles for stats on the read-only page
      return filteredArticles.length;
    }

    return [...pinnedArticles, ...filteredArticles].filter(
      (article) => !(article.id in seenArticles),
    ).length;
  });

  $effect(() => {
    onStatsChange?.(displayedUnreadAndUnseenCount);
  });

  // Ask Postgres which of these are the same story. Failing is not fatal: with
  // no groups every article maps to itself and the list is simply uncollapsed.
  $effect(() => {
    const ids = candidateArticles.map((article) => article.id);
    if (ids.length === 0) return;

    let cancelled = false;

    fetchSimilarArticleGroups(ids)
      .then((groups) => {
        if (!cancelled) similarGroups = groups;
      })
      .catch((error) => console.warn("Failed to group similar articles", error));

    return () => {
      cancelled = true;
    };
  });

  onMount(() => {
    density = getDensity();
    sortOrder = getSortOrder();

    window.addEventListener("keydown", handleKeydown);

    seenArticles = getSeenArticles();

    // Snapshot initial seen state for filtering so items marked as seen during
    // this session are not hidden immediately.
    initialSeenArticles = { ...seenArticles };

    const filters = getFilters();
    const prefs = getPreferences();

    searchQuery = filters.searchQuery;
    hideSeenArticles = prefs.hideSeenArticles;
    autoMarkAsSeen = prefs.autoMarkAsSeen;
    recentDays = prefs.recentDays;

    getSession()
      .then((session) => {
        userId = session?.user?.id || "";

        if (userId) {
          fetchStarredArticleIdsForUser(userId)
            .then((starred) => (starredArticles = starred))
            .catch((error) => console.warn("Failed to load stars", error));
        }
      })
      .catch(() => {
        userId = "";
      });

    // Mark initialization complete so filteredArticles can render.
    initialized = true;

    // Listen for filter changes
    window.addEventListener("filtersChanged", ((e: CustomEvent) => {
      searchQuery = e.detail.searchQuery;
      // When the search query changes, jump to the top so users see
      // results from the start of the list.
      try {
        window.scrollTo(0, 0);
      } catch (e) {
        /* ignore */
      }
    }) as EventListener);

    window.addEventListener("preferencesChanged", ((e: CustomEvent) => {
      hideSeenArticles = e.detail.hideSeenArticles;
      autoMarkAsSeen = e.detail.autoMarkAsSeen;
      recentDays = e.detail.recentDays;

      // Update scroll detection when autoMarkAsSeen changes
      if (autoMarkAsSeen && !scrollHandler) {
        setTimeout(() => {
          setupScrollDetection();
        }, 1000);
      } else if (!autoMarkAsSeen && scrollHandler) {
        window.removeEventListener("scroll", scrollHandler);
        scrollHandler = null;
      }
    }) as EventListener);

    window.addEventListener("readHistoryCleared", () => {
      persistedReadArticles = {};
      optimisticReadArticles = {};
      seenArticles = getSeenArticles();
      initialSeenArticles = { ...seenArticles };
    });

    // On activity update live seen map but do NOT update the initial snapshot
    // so articles are not hidden immediately during this session.
    window.addEventListener("noctua:activity", () => {
      seenArticles = getSeenArticles();
    });

    // Set up scroll detection for auto-marking as seen (with delay to prevent auto-marking on reload)
    if (autoMarkAsSeen) {
      setTimeout(() => {
        setupScrollDetection();
      }, 1000); // 1 second delay
    }

    return () => {
      window.removeEventListener("keydown", handleKeydown);
      if (undoTimer) clearTimeout(undoTimer);
      if (recommendToastTimer) clearTimeout(recommendToastTimer);
      if (scrollHandler) {
        window.removeEventListener("scroll", scrollHandler);
      }
    };
  });

  let readFetchRequest = 0;
  $effect(() => {
    if (!userId) {
      persistedReadArticles = {};
      return;
    }

    const articleIds = [
      ...articles.map((article) => article.id),
      ...recommendations
        .map((recommendation) => recommendation.article.id)
        .filter((id) => !articles.some((article) => article.id === id)),
    ];
    if (!articleIds.length) {
      persistedReadArticles = {};
      return;
    }

    const requestId = ++readFetchRequest;

    fetchReadArticlesForUser(userId, articleIds)
      .then((statuses) => {
        if (requestId !== readFetchRequest) {
          return;
        }

        persistedReadArticles = statuses;
      })
      .catch((error) => {
        if (requestId !== readFetchRequest) {
          return;
        }

        console.warn("Failed to fetch read statuses", error);
      });
  });

  function handleArticleClick(articleId: string) {
    const now = new Date().toISOString();
    optimisticReadArticles = {
      ...optimisticReadArticles,
      [articleId]: { timestamp: now },
    };

    if (hasUnseenInCluster(articleId)) {
      markClusterAsSeen(articleId);
    }

    if (!userId) {
      return;
    }

    markArticleAsReadForUser(userId, articleId)
      .then(() => {
        persistedReadArticles = {
          ...persistedReadArticles,
          [articleId]: { timestamp: now },
        };

        if (optimisticReadArticles[articleId]) {
          const next = { ...optimisticReadArticles };
          delete next[articleId];
          optimisticReadArticles = next;
        }
      })
      .catch((error) => {
        console.warn("Failed to sync read status", error);
      });
  }

</script>

{#if shownCount > 0}
  <div
    class="mb-4 flex flex-wrap items-center justify-between gap-2 border-b border-base-300/60 pb-3"
  >
    <div class="flex items-center gap-2 text-sm text-base-content/60">
      <span>{sortedArticles.length + pinnedArticles.length} articles</span>
      {#if refreshing}
        <span class="loading loading-spinner loading-xs"></span>
      {/if}
    </div>

    <div class="flex items-center gap-1">
      <button
        type="button"
        class="btn btn-ghost btn-sm gap-1"
        onclick={toggleSortOrder}
        title={sortOrder === "newest"
          ? "Newest first — click for oldest first"
          : "Oldest first — click for newest first"}
      >
        {#if sortOrder === "newest"}
          <ArrowDownWideNarrow class="h-4 w-4" />
          <span class="hidden sm:inline">Newest</span>
        {:else}
          <ArrowUpWideNarrow class="h-4 w-4" />
          <span class="hidden sm:inline">Oldest</span>
        {/if}
      </button>

      <button
        type="button"
        class="btn btn-ghost btn-sm gap-1"
        onclick={toggleDensity}
        title={density === "compact" ? "Switch to cards" : "Switch to a list"}
        aria-pressed={density === "compact"}
      >
        {#if density === "compact"}
          <LayoutGrid class="h-4 w-4" />
          <span class="hidden sm:inline">Cards</span>
        {:else}
          <List class="h-4 w-4" />
          <span class="hidden sm:inline">Compact</span>
        {/if}
      </button>

      {#if !onlyRead && !onlyStarred}
        <button
          type="button"
          class="btn btn-ghost btn-sm gap-1"
          onclick={requestMarkAllSeen}
          title="Mark everything shown as seen"
        >
          <CheckCheck class="h-4 w-4" />
          <span class="hidden sm:inline">Mark seen</span>
        </button>
      {/if}

      <!-- Nothing to press on a phone; the sm breakpoint is close enough to
           "has a keyboard" for a button whose only job is to explain one. -->
      <button
        type="button"
        class="btn btn-ghost btn-sm btn-square hidden sm:inline-flex"
        onclick={() => (showShortcuts = !showShortcuts)}
        title="Keyboard shortcuts (?)"
        aria-label="Keyboard shortcuts"
      >
        <Keyboard class="h-4 w-4" />
      </button>
    </div>
  </div>

  {#each groupedArticles as group (group.label)}
    <section class="mb-6">
      <!--
        Opaque, and the same fill as the header above it: two translucent panes
        stacked here each blur a different piece of the list behind them, and
        the tone where they meet does not match, which reads as a seam under
        the progress bar. The 1px is slack against sub-pixel rounding — the
        header's measured height is floored, so this always tucks under it
        rather than leaving a hairline.
      -->
      <h2
        class="sticky z-10 -mx-2 mb-3 bg-base-100 px-2 py-1 text-sm font-semibold text-base-content/70"
        style="top: calc(var(--noctua-header-height, 4rem) - 1px)"
      >
        {group.label}
      </h2>

      {#if density === "compact"}
        <ul class="divide-y divide-base-300/60">
          {#each group.items as { article, index, similar } (article.id)}
            <li
              data-article-id={article.id}
              class="isolate flex items-center gap-1 pr-1 transition-colors {focusedIndex ===
              index
                ? 'bg-base-200 ring-1 ring-primary/40'
                : ''} {recommended[article.id]
                ? 'border-l-4 border-secondary bg-secondary/10'
                : ''}"
            >
              <a
                href={article.url}
                target="_blank"
                rel="noopener noreferrer"
                onclick={() => handleArticleClick(article.id)}
                class="flex min-w-0 flex-1 items-baseline gap-3 px-2 py-2 hover:bg-base-200/60 {(article.id in
                  readArticles ||
                  article.id in seenArticles) && !noDim
                  ? 'opacity-50'
                  : ''}"
              >
                <span
                  class="h-2 w-2 shrink-0 rounded-full {article.id in
                    readArticles || article.id in seenArticles
                    ? 'bg-transparent'
                    : 'bg-primary'}"
                  aria-hidden="true"
                ></span>
                <span class="min-w-0 flex-1 truncate">
                  {article.title}
                  {#if recommendedBy(article.id)}
                    <span class="block truncate text-xs font-semibold text-secondary">
                      Recommended by {recommendedBy(article.id)}
                    </span>
                  {/if}
                </span>
                <span
                  class="hidden shrink-0 text-xs text-base-content/50 sm:inline"
                >
                  {article.feed_name}
                </span>
                <span class="shrink-0 text-xs tabular-nums text-base-content/40">
                  {relativeTime(article)}
                </span>
              </a>

              <button
                type="button"
                class="btn btn-ghost btn-xs btn-square shrink-0"
                onclick={() => toggleRecommend(article)}
                aria-pressed={!!recommended[article.id]?.mine}
                title={recommended[article.id]?.mine
                  ? "Withdraw your recommendation (n)"
                  : "Recommend to everyone (n)"}
              >
                <Megaphone
                  class="h-4 w-4 {recommended[article.id]?.mine
                    ? 'text-secondary'
                    : 'text-base-content/40'}"
                />
              </button>

              <button
                type="button"
                class="btn btn-ghost btn-xs btn-square shrink-0"
                onclick={() => toggleStar(article.id)}
                aria-pressed={!!starredArticles[article.id]}
                title={starredArticles[article.id] ? "Unstar" : "Star (s)"}
              >
                <Star
                  class="h-4 w-4 {starredArticles[article.id]
                    ? 'fill-warning text-warning'
                    : 'text-base-content/40'}"
                />
              </button>
            </li>

            {#if similar.length > 0}
              <li class="px-2 pb-2 pl-7">
                <!-- Sized for a thumb: 44px tall and full width below sm, back
                     to a small inline chip once there is a pointer. -->
                <button
                  type="button"
                  class="btn btn-sm min-h-11 w-full justify-start gap-1.5 border-primary/30 bg-primary/10 text-primary hover:bg-primary/20 sm:btn-xs sm:min-h-0 sm:w-auto"
                  aria-expanded={!!expandedGroups[
                    similarGroups[article.id] ?? article.id
                  ]}
                  onclick={() => toggleGroup(similarGroups[article.id] ?? article.id)}
                >
                  <Layers class="h-4 w-4" />
                  {expandedGroups[similarGroups[article.id] ?? article.id]
                    ? "Hide similar"
                    : `+${similar.length} similar`}
                  <ChevronDown
                    class="h-4 w-4 transition-transform {expandedGroups[
                      similarGroups[article.id] ?? article.id
                    ]
                      ? 'rotate-180'
                      : ''}"
                  />
                </button>

                {#if expandedGroups[similarGroups[article.id] ?? article.id]}
                  <ul class="mt-1 space-y-1 border-l border-base-300 pl-3">
                    {#each similar as duplicate (duplicate.id)}
                      <li>
                        <a
                          href={duplicate.url}
                          target="_blank"
                          rel="noopener noreferrer"
                          onclick={() => handleArticleClick(duplicate.id)}
                          class="flex items-baseline gap-3 py-1 text-sm text-base-content/70 hover:text-base-content"
                        >
                          <span class="min-w-0 flex-1 truncate">
                            {duplicate.title}
                          </span>
                          <span class="shrink-0 text-xs text-base-content/50">
                            {duplicate.feed_name}
                          </span>
                        </a>
                      </li>
                    {/each}
                  </ul>
                {/if}
              </li>
            {/if}
          {/each}
        </ul>
      {:else}
        <div class="grid grid-cols-1 gap-4 md:grid-cols-2 md:gap-6 xl:grid-cols-3">
          {#each group.items as { article, index, similar } (article.id)}
            <!-- isolate: ArticleCard lifts its body with `relative z-10`, which
                 otherwise competes with the sticky date header on equal terms
                 and wins on DOM order. Read cards happened to be dimmed with
                 opacity, which made a stacking context by accident and hid the
                 bug; unread ones cut straight across the date bar. -->
            <div
              data-article-id={article.id}
              class="isolate rounded-2xl {focusedIndex === index
                ? 'ring-2 ring-primary/50'
                : ''}"
            >
              <div class="relative">
                <ArticleCard
                  {article}
                  isRead={article.id in readArticles}
                  isSeen={article.id in seenArticles}
                  readTimestamp={readArticles[article.id]?.timestamp || null}
                  onArticleClick={() => handleArticleClick(article.id)}
                  {noDim}
                  recommendedBy={recommendedBy(article.id)}
                />

                <button
                  type="button"
                  class="btn btn-circle btn-ghost btn-sm absolute right-12 top-2 bg-base-100/70 backdrop-blur-sm"
                  onclick={() => toggleRecommend(article)}
                  aria-pressed={!!recommended[article.id]?.mine}
                  title={recommended[article.id]?.mine
                    ? "Withdraw your recommendation (n)"
                    : "Recommend to everyone (n)"}
                >
                  <Megaphone
                    class="h-4 w-4 {recommended[article.id]?.mine
                      ? 'text-secondary'
                      : 'text-base-content/50'}"
                  />
                </button>

                <button
                  type="button"
                  class="btn btn-circle btn-ghost btn-sm absolute right-2 top-2 bg-base-100/70 backdrop-blur-sm"
                  onclick={() => toggleStar(article.id)}
                  aria-pressed={!!starredArticles[article.id]}
                  title={starredArticles[article.id] ? "Unstar" : "Star (s)"}
                >
                  <Star
                    class="h-4 w-4 {starredArticles[article.id]
                      ? 'fill-warning text-warning'
                      : 'text-base-content/50'}"
                  />
                </button>

                {#if similar.length > 0}
                  <div class="mt-2">
                    <button
                      type="button"
                      class="btn btn-sm min-h-11 w-full gap-1.5 border-primary/30 bg-primary/10 text-primary hover:bg-primary/20 sm:btn-xs sm:min-h-0"
                      aria-expanded={!!expandedGroups[
                        similarGroups[article.id] ?? article.id
                      ]}
                      onclick={() =>
                        toggleGroup(similarGroups[article.id] ?? article.id)}
                    >
                      <Layers class="h-4 w-4" />
                      {expandedGroups[similarGroups[article.id] ?? article.id]
                        ? "Hide similar"
                        : `+${similar.length} similar`}
                      <ChevronDown
                        class="h-4 w-4 transition-transform {expandedGroups[
                          similarGroups[article.id] ?? article.id
                        ]
                          ? 'rotate-180'
                          : ''}"
                      />
                    </button>

                    {#if expandedGroups[similarGroups[article.id] ?? article.id]}
                      <ul class="mt-1 space-y-1 border-l border-base-300 pl-3">
                        {#each similar as duplicate (duplicate.id)}
                          <li>
                            <a
                              href={duplicate.url}
                              target="_blank"
                              rel="noopener noreferrer"
                              onclick={() => handleArticleClick(duplicate.id)}
                              class="block truncate py-0.5 text-sm text-base-content/70 hover:text-base-content"
                            >
                              {duplicate.title}
                              <span class="text-xs text-base-content/50">
                                · {duplicate.feed_name}
                              </span>
                            </a>
                          </li>
                        {/each}
                      </ul>
                    {/if}
                  </div>
                {/if}
              </div>
            </div>
          {/each}
        </div>
      {/if}
    </section>
  {/each}

  <!--
    Scroll room past the last article. Without it the end of the list stops a
    little below the header at maximum scroll — main's bottom padding keeps it
    there — so the last row never crosses the boundary above and is never
    marked seen, which leaves the unread count stuck at one.

    Only when there is a list: on an empty feed this would push the caught-up
    panel below the middle of the screen, which is the whole thing
    --noctua-feed-height exists to prevent.
  -->
  <div class="h-16"></div>
{/if}

<dialog class="modal" bind:this={markSeenDialog} onclose={cancelMarkAllSeen}>
  <div class="modal-box">
    <h3 class="text-lg font-bold">
      Mark {pendingMarkSeen.length}
      {pendingMarkSeen.length === 1 ? "article" : "articles"} as seen?
    </h3>
    <p class="py-4 text-sm text-base-content/70">
      Everything currently shown counts as seen on this device. Your read
      history does not change. You can undo it for fifteen seconds afterwards.
    </p>
    <div class="modal-action">
      <button class="btn btn-ghost" onclick={cancelMarkAllSeen}>Cancel</button>
      <button class="btn btn-primary gap-1" onclick={confirmMarkAllSeen}>
        <CheckCheck class="h-4 w-4" />
        Mark seen
      </button>
    </div>
  </div>
  <form method="dialog" class="modal-backdrop">
    <button aria-label="Cancel">close</button>
  </form>
</dialog>

{#if recommendToast}
  <div class="toast toast-center toast-top z-50">
    <div class="alert alert-info shadow-lg">
      <Megaphone class="h-4 w-4" />
      <span>{recommendToast}</span>
    </div>
  </div>
{/if}

{#if undoable.length > 0}
  <div class="toast toast-center toast-bottom z-50">
    <div class="alert alert-info shadow-lg">
      <span>{undoable.length} marked seen</span>
      <button class="btn btn-ghost btn-sm gap-1" onclick={undoMarkAllSeen}>
        <Undo2 class="h-4 w-4" />
        Undo
      </button>
    </div>
  </div>
{/if}

{#if showShortcuts}
  <div
    class="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
    role="button"
    tabindex="-1"
    onclick={() => (showShortcuts = false)}
    onkeydown={(e) => e.key === "Escape" && (showShortcuts = false)}
  >
    <div class="card w-full max-w-md bg-base-200 shadow-xl">
      <div class="card-body">
        <h2 class="card-title text-base">Keyboard shortcuts</h2>
        <dl class="mt-2 space-y-1 text-sm">
          {#each SHORTCUTS as [keys, description] (keys)}
            <div class="flex items-center justify-between gap-4">
              <dt class="text-base-content/70">{description}</dt>
              <dd><kbd class="kbd kbd-sm">{keys}</kbd></dd>
            </div>
          {/each}
        </dl>
      </div>
    </div>
  </div>
{/if}

{#if !onlyRead && !onlyStarred}
  <!-- Sized to the viewport *below* the sticky header (--noctua-feed-height,
       defined in app.css) so it sits in the same place whether it is scrolled
       to at the end of a full feed or shown on its own with nothing to read. -->
  <div
    class="flex min-h-[var(--noctua-feed-height)] items-center justify-center bg-base-100 transition-transform duration-150"
    style={pullDistance > 0
      ? `transform: translateY(-${Math.round(pullDistance / 2)}px)`
      : ""}
    ontouchstart={onTouchStart}
    ontouchmove={onTouchMove}
    ontouchend={onTouchEnd}
    ontouchcancel={onTouchEnd}
  >
    <div
      class="w-full max-w-3xl pb-8 text-center md:pb-12"
    >
      <!-- No card: the owl sits on the page's own background, in any theme. -->
      <div class="mb-6 h-[min(56svh,460px)]">
        <NightOwl
          pull={pullDistance / PULL_THRESHOLD}
          {refreshing}
        />
      </div>
      <h3 class="mb-2 text-2xl font-bold">
        {shownCount === 0 ? "Nothing new" : "That's everything"}
      </h3>
      <p class="mb-6 px-6 text-base-content/60 md:px-16">
        {shownCount === 0
          ? hiddenOlderCount > 0
            ? `You have seen everything from ${recentDaysPhrase(recentDays)}. Pull up or refresh for what came in since.`
            : "Every article here has been seen, or your filters hide the rest. Pull up or refresh for what came in since."
          : hiddenOlderCount > 0
            ? `That was ${recentDaysPhrase(recentDays)}. Refresh to fetch what came in since and clear what you've seen.`
            : "Refresh to fetch what came in since and clear what you've seen."}
      </p>
      <div class="flex items-center justify-center gap-3">
        <button
          class="btn btn-primary"
          onclick={() => void refresh()}
          disabled={refreshing}
        >
          Refresh
        </button>
        {#if hiddenOlderCount > 0}
          <button class="btn btn-ghost" onclick={() => void revealOlder()}>
            Show {hiddenOlderCount} older
            {hiddenOlderCount === 1 ? "article" : "articles"}
          </button>
        {/if}
      </div>

      {#if onRefresh}
        <!-- Touch only: there is no gesture to explain to a mouse, which has
             the button above and `r` on the keyboard. -->
        <p class="mt-6 px-6 text-sm text-base-content/50 sm:hidden">
          {#if refreshing}
            Refreshing…
          {:else if pullDistance >= PULL_THRESHOLD}
            Let go to send the owl
          {:else}
            Keep pulling up to refresh
          {/if}
        </p>
      {/if}
    </div>
  </div>
{/if}
