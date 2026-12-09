<script lang="ts" module>
  import dayjs, { type Dayjs } from "dayjs";
  import type { CarDrivePeriod } from "../../lib/data";

  /** As the Android app (RecentDrives.kt): how far back the log asks. */
  export const RECENT_DRIVE_DAYS = 14;
  /** Fewer only when there are not this many drives at all. */
  const MIN_DRIVES = 3;

  /** Newest first: every drive that ended today, and at least the last three. */
  export function pickRecentDrives(
    drives: CarDrivePeriod[],
    today: Dayjs = dayjs(),
  ): CarDrivePeriod[] {
    const newestFirst = [...drives].sort(
      (a, b) => dayjs(b.started_at).valueOf() - dayjs(a.started_at).valueOf(),
    );
    const fromToday = newestFirst.filter((d) =>
      dayjs(d.ended_at).isSame(today, "day"),
    ).length;
    return newestFirst.slice(0, Math.max(MIN_DRIVES, fromToday));
  }
</script>

<script lang="ts">
  interface Props {
    drives: CarDrivePeriod[];
  }

  let { drives }: Props = $props();

  function formatDuration(startIso: string, endIso: string): string {
    const minutes = Math.round(dayjs(endIso).diff(dayjs(startIso), "minute"));
    const hours = Math.floor(minutes / 60);
    return hours > 0 ? `${hours} h ${minutes % 60} min` : `${minutes} min`;
  }
</script>

{#if drives.length > 0}
  <section class="rounded-2xl border border-info/20 bg-info/5 p-4">
    <h2
      class="text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content/55"
    >
      Recent drives
    </h2>
    <div class="mt-2 divide-y divide-base-content/5 text-sm">
      {#each drives as drive (drive.started_at)}
        <div class="flex items-center justify-between gap-3 py-1.5">
          <span class="text-base-content/75">
            {dayjs(drive.started_at).format("ddd D MMM, HH:mm")} – {dayjs(
              drive.ended_at,
            ).format("HH:mm")}
          </span>
          <span class="flex items-center gap-2">
            {#if drive.reporter_count > 1}
              <span class="badge badge-info badge-sm badge-outline"
                >{drive.reporter_count} phones</span
              >
            {/if}
            <span class="font-semibold tabular-nums"
              >{formatDuration(drive.started_at, drive.ended_at)}</span
            >
          </span>
        </div>
      {/each}
    </div>
  </section>
{/if}
