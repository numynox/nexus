<script lang="ts">
  import { Palette } from "lucide-svelte";
  import { ThemePicker } from "@nexus/ui";
  import { RECENT_DAYS_OPTIONS, type RecentDays } from "../../lib/recentWindow";

  interface Props {
    currentTheme: string;
    hideSeenArticles: boolean;
    autoMarkAsSeen: boolean;
    recentDays: RecentDays;
    onThemeChange: (theme: string) => void;
    onPreferencesChange: () => void;
  }

  let {
    currentTheme,
    hideSeenArticles = $bindable(false),
    autoMarkAsSeen = $bindable(false),
    recentDays = $bindable(),
    onThemeChange,
    onPreferencesChange,
  }: Props = $props();
</script>

<section class="card bg-base-200 shadow-sm overflow-hidden">
  <div class="card-body p-6 lg:p-8">
    <h2 class="text-xl font-bold mb-6 flex items-center gap-2">
      <Palette class="h-5 w-5" /> Appearance
    </h2>

    <div class="space-y-4">
      <label class="flex items-center justify-between gap-4 cursor-pointer">
        <div class="flex-1">
          <span class="font-semibold block">Hide Seen Articles</span>
          <span class="text-sm text-base-content/60"
            >Seen articles will be hidden on next page load</span
          >
        </div>
        <input
          type="checkbox"
          class="toggle toggle-primary"
          bind:checked={hideSeenArticles}
          onchange={onPreferencesChange}
        />
      </label>

      <label class="flex items-center justify-between gap-4 cursor-pointer">
        <div class="flex-1">
          <span class="font-semibold block">Auto-Mark as Seen</span>
          <span class="text-sm text-base-content/60"
            >Automatically mark articles as seen when scrolled past</span
          >
        </div>
        <input
          type="checkbox"
          class="toggle toggle-primary"
          bind:checked={autoMarkAsSeen}
          onchange={onPreferencesChange}
        />
      </label>

      <label class="flex items-center justify-between gap-4 cursor-pointer">
        <div class="flex-1">
          <span class="font-semibold block">Feed Goes Back</span>
          <span class="text-sm text-base-content/60"
            >Older articles wait behind a button at the end of the feed</span
          >
        </div>
        <select
          class="select select-bordered w-auto"
          bind:value={recentDays}
          onchange={onPreferencesChange}
        >
          {#each RECENT_DAYS_OPTIONS as days (days)}
            <option value={days}>
              {days === 0 ? "No limit" : days === 1 ? "1 day" : `${days} days`}
            </option>
          {/each}
        </select>
      </label>
    </div>

    <div class="divider"></div>

    <div class="space-y-3">
      <div class="font-semibold text-sm">Color Theme</div>
      <ThemePicker current={currentTheme} onSelect={onThemeChange} />
    </div>
  </div>
</section>
