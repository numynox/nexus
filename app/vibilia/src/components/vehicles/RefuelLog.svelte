<script lang="ts">
  import dayjs from "dayjs";
  import {
    ChevronDown,
    Gauge,
    History,
    MapPin,
    PencilLine,
    Plus,
    ReceiptText,
  } from "lucide-svelte";
  import {
    fetchCarDistanceDrivenPerDay,
    fetchCarDrivePeriods,
    fetchCarExpensesForCar,
    fetchCarKmPerMonth,
    fetchOdometerReadingsForCar,
    fetchRefuelEventsForCar,
    type CarDistanceMonth,
    type CarDrivePeriod,
    type CarDrivenDay,
  } from "../../lib/data";
  import DistanceDrivenGraph, {
    drivenSince,
  } from "./DistanceDrivenGraph.svelte";
  import RecentDrives, {
    pickRecentDrives,
    RECENT_DRIVE_DAYS,
  } from "./RecentDrives.svelte";
  import ExpenseForm from "./ExpenseForm.svelte";
  import OdometerReadingForm from "./OdometerReadingForm.svelte";
  import RefuelForm from "./RefuelForm.svelte";

  interface Props {
    car: any;
    cars?: any[];
    onSelectCar?: (car: any) => void;
  }

  let { car, cars = [], onSelectCar }: Props = $props();
  let events = $state<any[]>([]);
  let refuelEvents = $state<any[]>([]);
  /** Distance and driving time per month, keyed "YYYY-MM". */
  let distanceByMonth = $state<Record<string, CarDistanceMonth>>({});
  /** The "Distance driven" graph's days; empty hides it. */
  let drivenDays = $state<CarDrivenDay[]>([]);
  /** Under the graph; empty hides the list. */
  let recentDrives = $state<CarDrivePeriod[]>([]);
  let loading = $state(true);
  let showForm = $state(false);
  let formType = $state<"refuel" | "expense" | "reading">("refuel");
  let editingEvent = $state<any | null>(null);
  let appliedInitialFormOpen = $state(false);

  function clearNewRefuelQueryParam() {
    if (typeof window === "undefined") return;

    const url = new URL(window.location.href);
    if (!url.searchParams.has("newRefuel")) return;

    url.searchParams.delete("newRefuel");
    const nextSearch = url.searchParams.toString();
    const nextUrl = `${url.pathname}${nextSearch ? `?${nextSearch}` : ""}${url.hash}`;
    window.history.replaceState({}, "", nextUrl);
  }

  $effect(() => {
    if (!car?.id) return;
    fetchEvents();
  });

  $effect(() => {
    if (appliedInitialFormOpen || !car?.id || typeof window === "undefined")
      return;

    const shouldOpenFromUrl =
      new URLSearchParams(window.location.search).get("newRefuel") === "1";

    if (!shouldOpenFromUrl) {
      appliedInitialFormOpen = true;
      return;
    }

    openCreateForm();
    appliedInitialFormOpen = true;
    clearNewRefuelQueryParam();
  });

  async function fetchEvents() {
    loading = true;
    const now = dayjs();
    const [refuels, expenses, readings, months, driven, drives] =
      await Promise.all([
        fetchRefuelEventsForCar(car.id),
        fetchCarExpensesForCar(car.id),
        fetchOdometerReadingsForCar(car.id),
        // Extra detail: the log still loads without it.
        fetchCarKmPerMonth(
          car.id,
          new Date(0).toISOString(),
          new Date().toISOString(),
        ).catch(() => [] as CarDistanceMonth[]),
        fetchCarDistanceDrivenPerDay(car.id, drivenSince()).catch(
          () => [] as CarDrivenDay[],
        ),
        fetchCarDrivePeriods(
          car.id,
          now.subtract(RECENT_DRIVE_DAYS, "day").toISOString(),
          now.toISOString(),
        ),
      ]);
    drivenDays = driven;
    recentDrives = pickRecentDrives(drives, now);
    distanceByMonth = Object.fromEntries(
      months.map((month) => [month.month_key.slice(0, 7), month]),
    );

    // Calculate interval consumption using fuel level deltas so partial refuels are handled correctly.
    refuelEvents = refuels.map((e: any, i: number) => {
      let consumption = null;
      if (e.missed_previous_refuel) {
        return { ...e, consumption: null };
      }

      const next = refuels[i + 1]; // next in terms of historical order (earlier event)
      if (next) {
        const currentMileage = Number(e.mileage);
        const previousMileage = Number(next.mileage);
        const km = currentMileage - previousMileage;

        if (Number.isFinite(km) && km > 0) {
          const litersFilled = Number(e.liters);
          const currentFuelLevelAfter = Number(e.fuel_level_after);
          const previousFuelLevelAfter = Number(next.fuel_level_after);

          // fuelUsed = litersFilled + previousFuelAfter - currentFuelAfter
          let fuelUsed = litersFilled;
          if (
            Number.isFinite(previousFuelLevelAfter) &&
            Number.isFinite(currentFuelLevelAfter)
          ) {
            fuelUsed =
              litersFilled + previousFuelLevelAfter - currentFuelLevelAfter;
          }

          if (Number.isFinite(fuelUsed) && fuelUsed > 0) {
            consumption = (fuelUsed / km) * 100;
          }
        }
      }

      return { ...e, consumption };
    });

    events = [
      ...refuelEvents.map((entry) => ({
        ...entry,
        entryType: "refuel" as const,
      })),
      ...expenses.map((entry: any) => ({
        ...entry,
        entryType: "expense" as const,
      })),
      ...readings.map((entry) => ({
        ...entry,
        entryType: "reading" as const,
      })),
    ].sort(
      (a, b) =>
        dayjs(getEventTimestamp(b)).valueOf() -
        dayjs(getEventTimestamp(a)).valueOf(),
    );

    loading = false;
  }

  function formatFuelStation(station: any): string {
    if (!station) return "Other fuel station";
    const brand = station.brand || "";
    const place = station.place || "";
    const street = station.street || "";
    const houseNumber = station.house_number || "";
    return `${brand} ${place} (${street} ${houseNumber})`
      .replace(/\s+/g, " ")
      .trim();
  }

  function monthKey(event: any) {
    return dayjs(getEventTimestamp(event)).format("YYYY-MM");
  }

  function eventCost(event: any): number {
    return Number(
      event.entryType === "expense" ? event.amount : event.total_price,
    ) || 0;
  }

  /**
   * Everything spent per month, keyed "YYYY-MM". Odometer readings cost
   * nothing and are left out, so a month with only readings has no spend line
   * and does not start the comparisons early.
   */
  let spendByMonth = $derived(
    events.reduce<Record<string, number>>((byMonth, e) => {
      if (e.entryType === "reading") return byMonth;
      const key = monthKey(e);
      byMonth[key] = (byMonth[key] ?? 0) + eventCost(e);
      return byMonth;
    }, {}),
  );

  /**
   * The diary's one line: "12 € less than September". A month without entries
   * spent nothing; the first month has nothing before it to compare with. The
   * running month says "so far". Mirrors LogbookViewModel.spendComparison.
   */
  function formatSpendComparison(key: string): string {
    const months = Object.keys(spendByMonth).sort();
    // A month with only odometer readings spent nothing to compare.
    if (spendByMonth[key] === undefined) return "";
    const previous = dayjs(`${key}-01`).subtract(1, "month");
    const previousKey = previous.format("YYYY-MM");
    if (!months.length || previousKey < months[0]) return "";
    const difference = Math.round(
      (spendByMonth[key] ?? 0) - (spendByMonth[previousKey] ?? 0),
    );
    const name = previous.format("MMMM");
    const line =
      difference === 0
        ? `Same as ${name}`
        : `${Math.abs(difference)} € ${difference < 0 ? "less" : "more"} than ${name}`;
    return key === dayjs().format("YYYY-MM") ? `${line} so far` : line;
  }

  /** "628 km · 9 h driven". */
  function formatMonthDistance(key: string): string {
    const month = distanceByMonth[key];
    if (!month) return "";
    const km = month.km_driven + month.estimated_km;
    const minutes = Math.round(month.driving_hours * 60);
    const hours = Math.floor(minutes / 60);
    const duration =
      hours > 0
        ? `${hours} h${minutes % 60 ? ` ${minutes % 60} min` : ""}`
        : `${minutes} min`;
    return [
      km >= 1
        ? `${Math.round(km).toLocaleString("de-DE")} km`
        : null,
      minutes >= 1 ? `${duration} driven` : null,
    ]
      .filter(Boolean)
      .join(" · ");
  }

  function formatEventDate(value: string) {
    return dayjs(value).format("DD MMM YYYY");
  }

  function formatEventTime(value: string) {
    return dayjs(value).format("HH:mm");
  }

  function getEventTimestamp(event: any) {
    if (event.entryType === "expense") {
      return event.expensed_at || event.created_at;
    }
    if (event.entryType === "reading") {
      return event.read_at;
    }
    return event.fueled_at || event.timestamp || event.created_at;
  }

  function formatPricePerLiter(event: any) {
    return (
      event.price_per_liter_calculated ||
      (event.liters ? event.total_price / event.liters : 0)
    ).toFixed(3);
  }

  function formatMileage(value: number) {
    return value.toLocaleString("de-DE");
  }

  function openCreateForm() {
    formType = "refuel";
    editingEvent = null;
    showForm = true;
  }

  function openExpenseForm() {
    formType = "expense";
    editingEvent = null;
    showForm = true;
  }

  function openEditForm(event: any) {
    formType = "refuel";
    editingEvent = event;
    showForm = true;
  }

  function openEditExpenseForm(event: any) {
    formType = "expense";
    editingEvent = event;
    showForm = true;
  }

  function openReadingForm(event: any = null) {
    formType = "reading";
    editingEvent = event;
    showForm = true;
  }

  function closeForm() {
    showForm = false;
    editingEvent = null;
  }

  function getPreviousMileage(eventId: number): number | null {
    const index = refuelEvents.findIndex((event) => event.id === eventId);
    if (index === -1) return null;
    return refuelEvents[index + 1]?.mileage ?? null;
  }

  function getNextMileage(eventId: number): number | null {
    const index = refuelEvents.findIndex((event) => event.id === eventId);
    if (index === -1) return null;
    return refuelEvents[index - 1]?.mileage ?? null;
  }

  let dialogEl = $state<HTMLDialogElement | null>(null);

  $effect(() => {
    if (!dialogEl) return;
    if (showForm) {
      dialogEl.showModal();
    } else {
      dialogEl.close();
    }
  });
</script>

<div class="space-y-6">
  <div
    class="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between"
  >
    <div class="order-2 sm:order-1">
      {#if cars.length > 1}
        <div class="flex flex-col items-start gap-1">
          {#if car.plate}
            <span
              class="inline-flex items-center rounded border-2 border-base-content/60 bg-base-100 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content"
            >
              {car.plate}
            </span>
          {/if}
          <div class="dropdown">
            <button
              type="button"
              tabindex="0"
              class="btn btn-ghost btn-sm px-0 min-h-0 h-auto normal-case hover:outline hover:outline-2 hover:outline-base-content/20"
            >
              <span
                class="flex items-center gap-2 text-3xl font-black tracking-tight text-base-content"
              >
                {car.name}
                <ChevronDown class="w-5 h-5" />
              </span>
            </button>
            <ul
              class="menu dropdown-content z-[1] mt-2 w-64 rounded-box bg-base-200 p-2 shadow-xl border border-base-content/10"
            >
              {#each cars as selectableCar (selectableCar.id)}
                {#if selectableCar.id !== car.id}
                  <li>
                    <button
                      type="button"
                      onclick={() => onSelectCar?.(selectableCar)}
                    >
                      <span class="font-semibold">{selectableCar.name}</span>
                    </button>
                  </li>
                {/if}
              {/each}
            </ul>
          </div>
        </div>
      {:else}
        <div class="flex flex-col items-start gap-1">
          {#if car.plate}
            <span
              class="inline-flex items-center rounded border-2 border-base-content/60 bg-base-100 px-2 py-0.5 text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content"
            >
              {car.plate}
            </span>
          {/if}
          <h2 class="text-3xl font-black text-base-content tracking-tight">
            {car.name}
          </h2>
        </div>
      {/if}
    </div>

    <div
      class="order-1 flex w-full flex-wrap items-center justify-end gap-2 sm:order-2 sm:w-auto"
    >
      <button
        class="btn btn-soft btn-accent gap-2"
        onclick={() => openReadingForm()}
      >
        <Gauge class="w-4 h-4" /> Log Reading
      </button>
      <button
        class="btn btn-soft btn-secondary gap-2"
        onclick={openExpenseForm}
      >
        <ReceiptText class="w-4 h-4" /> Log Expense
      </button>
      <button class="btn btn-primary gap-2" onclick={openCreateForm}>
        <Plus class="w-4 h-4" /> Log Refuel
      </button>
    </div>
  </div>

  <dialog
    bind:this={dialogEl}
    class="modal modal-bottom sm:modal-middle"
    onclose={closeForm}
  >
    <div
      class="modal-box flex max-h-screen flex-col p-0 sm:max-h-[90vh] sm:max-w-3xl"
    >
      <div class="shrink-0 border-b border-base-content/10 px-4 py-4 sm:px-6">
        <div class="flex items-start justify-between gap-4">
          <div>
            <div
              class="text-xs font-semibold uppercase tracking-[0.24em] text-base-content/50"
            >
              {car.plate ? `${car.plate} • ${car.name}` : car.name}
            </div>
            <h3
              class="mt-1 text-2xl font-black tracking-tight text-base-content"
            >
              {formType === "reading"
                ? editingEvent
                  ? "Edit Odometer Reading"
                  : "Log Odometer Reading"
                : formType === "expense"
                ? editingEvent
                  ? "Edit Expense"
                  : "Log Expense"
                : editingEvent
                  ? "Edit Refuel"
                  : "Log Refuel"}
            </h3>
          </div>
          <button
            type="button"
            class="btn btn-ghost btn-sm"
            onclick={closeForm}
          >
            Close
          </button>
        </div>
      </div>

      <div class="min-h-0 flex-1 overflow-y-auto px-4 py-4 sm:px-6 sm:py-6">
        {#if showForm}
          {#if formType === "refuel"}
            <RefuelForm
              {car}
              existingEvent={editingEvent}
              previousMileage={editingEvent
                ? getPreviousMileage(editingEvent.id)
                : (refuelEvents[0]?.mileage ?? null)}
              nextMileage={editingEvent
                ? getNextMileage(editingEvent.id)
                : null}
              submitLabel={editingEvent ? "Update Refuel" : "Save Refuel"}
              onSuccess={() => {
                closeForm();
                fetchEvents();
              }}
              onCancel={closeForm}
            />
          {:else if formType === "reading"}
            <OdometerReadingForm
              {car}
              existingReading={editingEvent}
              onSuccess={() => {
                closeForm();
                fetchEvents();
              }}
              onCancel={closeForm}
            />
          {:else}
            <ExpenseForm
              {car}
              existingExpense={editingEvent}
              submitLabel={editingEvent ? "Update Expense" : "Save Expense"}
              onSuccess={() => {
                closeForm();
                fetchEvents();
              }}
              onCancel={closeForm}
            />
          {/if}
        {/if}
      </div>
    </div>
    <button class="modal-backdrop" onclick={closeForm} aria-label="Close"
    ></button>
  </dialog>

  {#if loading}
    <div class="flex justify-center py-8">
      <span class="loading loading-spinner text-primary"></span>
    </div>
  {:else}
    <DistanceDrivenGraph days={drivenDays} />
    <RecentDrives drives={recentDrives} />
    <div class="relative">
      {#if events.length > 0}
        <div
          class="absolute bottom-4 left-[0.875rem] top-4 w-px bg-gradient-to-b from-primary/25 via-base-content/10 to-transparent"
        ></div>
      {/if}

      <div class="space-y-3">
        {#each events as e, i (`${e.entryType}-${e.id}`)}
          {#if i === 0 || monthKey(events[i - 1]) !== monthKey(e)}
            <div
              class="flex flex-wrap items-baseline justify-between gap-x-3 pl-8 pt-2 text-xs sm:pl-10"
            >
              <span
                class="font-semibold uppercase tracking-wide text-base-content/50"
              >
                {dayjs(getEventTimestamp(e)).format("MMMM YYYY")}
              </span>
              <span class="tabular-nums text-base-content/40">
                {formatMonthDistance(monthKey(e))}
              </span>
              <span
                class="flex w-full flex-wrap items-baseline justify-between gap-x-3 tabular-nums"
              >
                {#if formatSpendComparison(monthKey(e))}
                  {@const comparison = formatSpendComparison(monthKey(e))}
                  <!-- No text-success: in lofi, the default theme, it is a pale green near 1.3:1 on white. -->
                  <span class="text-base-content/70">{comparison}</span>
                {:else}
                  <span></span>
                {/if}
                {#if spendByMonth[monthKey(e)] !== undefined}
                  <span class="font-semibold text-base-content/70">
                    {spendByMonth[monthKey(e)].toFixed(2)} €
                  </span>
                {/if}
              </span>
            </div>
          {/if}
          <article class="relative pl-8 sm:pl-10">
            <div
              class="absolute left-[0.875rem] top-[0.5rem] flex h-4 w-4 -translate-x-1/2 items-center justify-center rounded-full border border-primary/25 bg-base-100"
            >
              <div
                class="h-2 w-2 rounded-full {e.entryType === 'expense'
                  ? 'bg-secondary/85'
                  : e.entryType === 'reading'
                    ? 'bg-accent/85'
                    : 'bg-primary/85'}"
              ></div>
            </div>

            <div class="pb-4 pt-1 sm:pb-5">
              <div class="flex items-center justify-between gap-3">
                <div
                  class="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-sm text-base-content/80"
                >
                  <span class="font-semibold text-base-content sm:text-base">
                    {formatEventDate(getEventTimestamp(e))}
                  </span>
                  <span class="text-base-content/40">•</span>
                  <span>{formatEventTime(getEventTimestamp(e))}</span>
                </div>

                {#if e.entryType === "refuel"}
                  <button
                    type="button"
                    class="btn btn-ghost btn-xs gap-1.5 rounded-full border border-base-content/10 px-2.5 text-base-content/70 hover:text-base-content"
                    onclick={() => openEditForm(e)}
                  >
                    <PencilLine class="h-3.5 w-3.5" /> Edit
                  </button>
                {:else if e.entryType === "reading"}
                  <button
                    type="button"
                    class="btn btn-ghost btn-xs gap-1.5 rounded-full border border-base-content/10 px-2.5 text-base-content/70 hover:text-base-content"
                    onclick={() => openReadingForm(e)}
                  >
                    <PencilLine class="h-3.5 w-3.5" /> Edit
                  </button>
                {:else}
                  <button
                    type="button"
                    class="btn btn-ghost btn-xs gap-1.5 rounded-full border border-base-content/10 px-2.5 text-base-content/70 hover:text-base-content"
                    onclick={() => openEditExpenseForm(e)}
                  >
                    <PencilLine class="h-3.5 w-3.5" /> Edit
                  </button>
                {/if}
              </div>

              {#if e.entryType === "refuel"}
                <div class="mt-4 grid grid-cols-2 gap-3">
                  <div
                    class="rounded-xl border border-success/20 bg-success/5 px-3.5 py-3"
                  >
                    <div
                      class="text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content/55"
                    >
                      Spent
                    </div>
                    <div
                      class="mt-1 text-2xl font-black tracking-tight text-success sm:text-[2rem]"
                    >
                      {e.total_price.toFixed(2)} €
                    </div>
                  </div>

                  <div
                    class="rounded-xl border border-info/20 bg-info/5 px-3.5 py-3"
                  >
                    <div
                      class="text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content/55"
                    >
                      Consumption
                    </div>
                    <div
                      class="mt-1 text-2xl font-black tracking-tight text-info sm:text-[1.7rem]"
                    >
                      {#if e.consumption}
                        {e.consumption.toFixed(2)}
                        <span class="text-sm font-bold">L/100km</span>
                      {:else}
                        <span class="text-base-content/35">—</span>
                      {/if}
                    </div>
                  </div>
                </div>

                <div class="mt-4 p-3">
                  <div
                    class="grid grid-cols-2 gap-x-4 gap-y-2 text-sm sm:grid-cols-4"
                  >
                    <div>
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Mileage
                      </div>
                      <div class="mt-0.5 font-semibold text-base-content">
                        {formatMileage(e.mileage)} km
                      </div>
                    </div>
                    <div>
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Amount
                      </div>
                      <div class="mt-0.5 font-semibold text-base-content">
                        {e.liters} L
                      </div>
                    </div>
                    <div>
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Price per liter
                      </div>
                      <div class="mt-0.5 font-semibold text-base-content">
                        {formatPricePerLiter(e)} €
                      </div>
                    </div>
                    <div>
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Fuel station
                      </div>
                      <div
                        class="mt-0.5 flex items-center gap-1.5 text-base-content/80"
                      >
                        <MapPin
                          class="h-3.5 w-3.5 shrink-0 text-base-content/50"
                        />
                        <span class="truncate"
                          >{formatFuelStation(e.fuel_station)}</span
                        >
                      </div>
                    </div>
                  </div>
                </div>
              {:else if e.entryType === "reading"}
                <div class="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div
                    class="rounded-xl border border-accent/20 bg-accent/5 px-3.5 py-3"
                  >
                    <div
                      class="text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content/55"
                    >
                      Odometer reading
                    </div>
                    <div
                      class="mt-1 text-2xl font-black tracking-tight text-base-content sm:text-[2rem]"
                    >
                      {formatMileage(e.mileage)} km
                    </div>
                    {#if e.notes}
                      <div class="mt-1 text-sm text-base-content/70">
                        {e.notes}
                      </div>
                    {/if}
                  </div>
                </div>
              {:else}
                <div class="mt-4 grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <div
                    class="rounded-xl border border-secondary/20 bg-secondary/5 px-3.5 py-3"
                  >
                    <div
                      class="text-[11px] font-semibold uppercase tracking-[0.14em] text-base-content/55"
                    >
                      Expense
                    </div>
                    <div
                      class="mt-1 text-2xl font-black tracking-tight text-secondary sm:text-[2rem]"
                    >
                      {Number(e.amount).toFixed(2)}€
                    </div>
                    <div
                      class="mt-1 text-base font-black tracking-tight text-base-content"
                    >
                      {e.title}
                    </div>
                  </div>
                </div>

                <div class="mt-4 p-3">
                  <div
                    class="grid grid-cols-2 gap-x-4 gap-y-2 text-sm sm:grid-cols-4"
                  >
                    <div>
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Mileage
                      </div>
                      <div class="mt-0.5 font-semibold text-base-content">
                        {e.mileage ? `${formatMileage(e.mileage)} km` : "—"}
                      </div>
                    </div>
                    <div>
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Category
                      </div>
                      <div class="mt-0.5 font-semibold text-base-content">
                        {e.category || "Other"}
                      </div>
                    </div>
                    <div class="col-span-2 sm:col-span-2">
                      <div
                        class="text-[11px] uppercase tracking-[0.12em] text-base-content/50"
                      >
                        Notes
                      </div>
                      <div class="mt-0.5 font-semibold text-base-content/80">
                        {e.notes || "—"}
                      </div>
                    </div>
                  </div>
                </div>
              {/if}
            </div>
          </article>
        {:else}
          <div
            class="text-center py-16 bg-base-200/50 rounded-box border-2 border-dashed border-base-content/10"
          >
            <History class="w-16 h-16 mx-auto text-base-content/10 mb-4" />
            <p class="text-base-content/40 font-medium">No entries yet.</p>
            <p class="text-xs text-base-content/30 mt-1">
              Tap "Log Refuel" or "Log Expense" to add your first entry.
            </p>
          </div>
        {/each}
      </div>
    </div>
  {/if}
</div>
