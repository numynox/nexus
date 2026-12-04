<script lang="ts">
  /**
   * The trip on a map (abeona-design.md §9, Map; tripmap.ts). Off the travel
   * day the whole route. On it the route as the journey bar draws it,
   * burgundy behind the traveller and muted ahead, the stops that matter now
   * named, the traveller with a direction, and the train to catch on its way
   * here; the small map frames what this moment is about. Full screen it
   * follows the traveller until panned, frames the ride or the whole trip on
   * request or cycles through Now, This ride and Whole trip on its own until
   * a hand takes over, names every stop, and a tapped stop shows its time and
   * platform.
   */
  import { Check, ChevronDown, LocateFixed, Repeat, Route, TrainFront, X } from "lucide-svelte";
  import { untrack } from "svelte";
  import { cssColor, isDarkTheme } from "../../lib/basemap";
  import type { ApproachRun, Leg } from "../../lib/transit";
  import { type LabelInput, labelRank, mapName, placeLabels, type ScreenPoint } from "../../lib/maplabels";
  import { type LineKind, type MapMarkerInput, type MapMoment, type MapStop, type Point, tripMap, viewsTakeTurns } from "../../lib/tripmap";
  import MapFrame from "../MapFrame.svelte";
  import PlatformBox from "../common/PlatformBox.svelte";
  import ShiftedTime from "../common/ShiftedTime.svelte";

  interface Props {
    legs: Leg[];
    /** The moment of the travel day; off it the overview. */
    moment?: MapMoment;
    /** The ride the day is about: on board, or the one to catch. */
    legIndex?: number | null;
    now?: number;
    /** The traveller on the map; moves without the trip being drawn again. */
    marker?: MapMarkerInput | null;
    /** The train to catch's run up to the boarding stop (abeona-transit approach). */
    approach?: ApproachRun | null;
    /** Drawn muted under the legs: the trip, when the legs are an alternative to it. */
    context?: Leg[];
    /** Added to the frame's own: the trip page makes it the full height of its pane in tray-table mode. */
    class?: string;
    /** False: a still picture, never full screen. */
    expandable?: boolean;
  }

  let {
    legs,
    moment = "overview",
    legIndex = null,
    now = Date.now(),
    marker = null,
    approach = null,
    context = [],
    class: klass = "",
    expandable = true,
  }: Props = $props();

  const scene = $derived(tripMap({ legs, moment, legIndex, now, marker, approach }));
  const live = $derived(moment !== "overview" && moment !== "arrived");

  let leaflet: typeof import("leaflet") | null = null;
  let map: import("leaflet").Map | null = null;
  let layer: import("leaflet").LayerGroup | null = null;
  let full = $state(false);
  /** Full screen: what the camera keeps in view. "now" follows the moment until the map is panned. */
  let view = $state<"now" | "ride" | "trip">("now");
  let following = $state(true);
  /**
   * On the travel day the views take turns, Now, This ride, Whole trip, on the
   * small map and full screen alike, until one is chosen from the menu or the
   * map is panned.
   */
  let touring = $state(true);
  const VIEWS = [
    { id: "now", label: "Now" },
    { id: "ride", label: "This ride" },
    { id: "trip", label: "Whole trip" },
  ] as const;
  const viewLabel = $derived(VIEWS.find((v) => v.id === view)?.label ?? "Now");
  let selected = $state<MapStop | null>(null);
  let zoom = $state(0);
  /** The stops' names on the map, placed by layoutLabels. */
  let labels: { i: number; stop: MapStop; name: import("leaflet").Marker; gap: number }[] = [];
  /** The map has a view: before it, nothing can be projected. */
  let viewSet = false;

  /** How long each view stands while the views take turns. */
  const TOUR_MS = 8000;
  /** A ride's line, in px; its casing adds CASING either side, in the map's own tone. */
  const RIDE_WIDTH = 3.5;
  const CASING = 1.5;
  /** A stop's dot, in px: the one that matters now, the ends and changes, the stops passed by (Android: stopDot). */
  const dotRadius = (stop: MapStop) => (stop.highlight ? 6 : stop.role !== "stop" ? 4.5 : 2.5);
  /** How far names keep from a stop's centre, its ring included (Android: stopRadius). */
  const dotReach = (stop: MapStop) => (stop.highlight ? 8 : stop.role !== "stop" ? 6 : 4);
  /** The full-screen controls: the camera keeps the route clear of them. */
  let controlsEl: HTMLElement | null = $state(null);

  /** One look for each kind of line (abeona-design.md §3: burgundy route, muted ahead, bad for what does not run). */
  function lineStyle(kind: LineKind, estimated: boolean) {
    const primary = cssColor("--color-primary", "#8c1d40");
    const muted = cssColor("--ab-muted", "#6b5f57");
    const ink = cssColor("--ab-ink", "#2a211c");
    const bad = cssColor("--ab-bad", "#c4372b");
    const dash = estimated ? "8 12" : undefined;
    switch (kind) {
      case "route":
      case "travelled":
        return { color: primary, weight: RIDE_WIDTH, opacity: 1, casing: !estimated, dashArray: dash };
      case "ahead":
        return { color: primary, weight: RIDE_WIDTH, opacity: 0.5, casing: !estimated, dashArray: dash };
      case "later":
        return { color: muted, weight: 3, opacity: 0.6, casing: false, dashArray: dash };
      case "cancelled":
        return { color: bad, weight: RIDE_WIDTH, opacity: 1, casing: !estimated, dashArray: dash };
      case "approach":
        return { color: muted, weight: 2.5, opacity: 0.8, casing: false, dashArray: "4 6" };
      case "walk":
        return { color: ink, weight: 2.5, opacity: 0.6, casing: false, dashArray: "2 6" };
    }
  }

  /** An arrow pointing the way of travel, for the traveller and the train. */
  function arrowIcon(L: typeof import("leaflet"), heading: number, color: string, faded: boolean) {
    return L.divIcon({
      className: "abeona-map-arrow",
      iconSize: [44, 44],
      iconAnchor: [22, 22],
      html: `<svg viewBox="0 0 44 44" width="44" height="44" style="transform: rotate(${heading}deg); opacity: ${faded ? 0.45 : 1}" aria-hidden="true"><path d="M22 5 L27 13 L17 13 Z" fill="${color}" stroke="white" stroke-width="1.5" stroke-linejoin="round"/></svg>`,
    });
  }

  /** The train to catch: a badge (abeona-design.md §7), the train glyph in the muted ring of a part still ahead. */
  function trainIcon(L: typeof import("leaflet")) {
    const card = cssColor("--ab-card", "#ffffff");
    const muted = cssColor("--ab-muted", "#6b5f57");
    return L.divIcon({
      className: "abeona-map-train",
      iconSize: [30, 30],
      iconAnchor: [15, 15],
      html: `<span style="display:grid;place-items:center;width:30px;height:30px;border-radius:999px;background:${card};border:2px solid ${muted};box-shadow:0 2px 8px rgb(0 0 0 / .18)"><svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="${muted}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M8 3.1V7a4 4 0 0 0 8 0V3.1"/><path d="m9 15-1-1"/><path d="m15 15 1-1"/><path d="M9 19c-2.8 0-5-2.2-5-5v-4a8 8 0 0 1 16 0v4c0 2.8-2.2 5-5 5Z"/><path d="m8 19-2 3"/><path d="m16 19 2 3"/></svg></span>`,
    });
  }

  function draw() {
    const L = leaflet;
    if (!L || !map || !layer) return;
    layer.clearLayers();
    const primary = cssColor("--color-primary", "#8c1d40");
    const ink = cssColor("--ab-ink", "#2a211c");
    const muted = cssColor("--ab-muted", "#6b5f57");
    const card = cssColor("--ab-card", "#ffffff");
    // The map's own tone: what a casing and a name's halo are drawn in, so they part the route from the tiles without a glare.
    const ground = isDarkTheme() ? "#262624" : "#ffffff";
    const latLng = (p: Point): [number, number] => [p[1], p[0]];

    // The trip under an alternative: muted, so the alternative stands out.
    for (const leg of context) {
      const pts = (leg.polyline && leg.polyline.length > 1 ? leg.polyline : []).map(latLng);
      if (pts.length > 1) L.polyline(pts, { color: muted, weight: 2.5, opacity: 0.4, interactive: false }).addTo(layer);
    }

    for (const line of scene.lines) {
      const style = lineStyle(line.kind, line.estimated);
      const pts = line.points.map(latLng);
      // A casing in the map's tone keeps a ride readable on any basemap; a dashed guess goes without, or the casing would fill its gaps.
      if (style.casing) L.polyline(pts, { color: ground, weight: style.weight + 2 * CASING, opacity: 0.9, lineCap: "round", lineJoin: "round", interactive: false }).addTo(layer);
      L.polyline(pts, {
        color: style.color,
        weight: style.weight,
        opacity: style.opacity,
        dashArray: style.dashArray,
        lineCap: style.dashArray ? "butt" : "round",
        lineJoin: "round",
        interactive: false,
      }).addTo(layer);
    }

    // Stops: ends and changes larger, highlighted ones ringed in burgundy, passed ones muted.
    for (const stop of scene.stops) {
      const big = stop.role !== "stop";
      const ring = stop.highlight ? primary : stop.passed ? muted : ink;
      const dot = L.circleMarker([stop.lat, stop.lon], {
        radius: dotRadius(stop),
        color: ring,
        weight: stop.highlight ? 2.5 : big ? 2 : 1.5,
        fillColor: stop.role === "end" && !stop.passed ? ink : card,
        fillOpacity: 1,
        opacity: stop.passed ? 0.7 : 1,
      });
      dot.on("click", () => {
        if (full) selected = stop;
      });
      dot.addTo(layer);
    }

    // Their names, where placeLabels puts them (layoutLabels): what matters now on the small map; every stop
    // full screen, the passed-by ones once zoomed in.
    labels = [];
    scene.stops.forEach((stop, i) => {
      const big = stop.role !== "stop";
      if (!(stop.named || (full && (big || zoom >= 10)))) return;
      const el = document.createElement("span");
      el.className = `abeona-stop-name${stop.highlight ? " abeona-stop-name-strong" : ""}${stop.passed ? " abeona-stop-name-passed" : ""}`;
      el.style.setProperty("--halo", ground);
      el.textContent = mapName(stop.name);
      const icon = L.divIcon({ className: "abeona-map-name", html: el, iconSize: undefined });
      const name = L.marker([stop.lat, stop.lon], { icon, interactive: false, keyboard: false, zIndexOffset: 1000 - labelRank(stop) }).addTo(layer!);
      labels.push({ i, stop, name, gap: stop.highlight ? 9 : big ? 7 : 5 });
    });

    // The train to catch, on its way here.
    if (scene.train) {
      L.marker([scene.train.lat, scene.train.lon], { icon: trainIcon(L), keyboard: false, zIndexOffset: 500 })
        .bindTooltip("Your train", { direction: "top", offset: [0, -14], className: "abeona-map-label" })
        .addTo(layer);
    }

    // The traveller: accuracy, halo, direction, dot (hollow when it is only the timetable's estimate); faded once stale.
    const m = scene.marker;
    if (m) {
      const at: [number, number] = [m.lat, m.lon];
      const fade = m.stale ? 0.45 : 1;
      if (m.accuracy && m.accuracy > 25) {
        L.circle(at, { radius: m.accuracy, color: primary, weight: 1, opacity: 0.3 * fade, fillColor: primary, fillOpacity: 0.08 * fade, interactive: false }).addTo(layer);
      }
      L.circleMarker(at, { radius: 14, stroke: false, fillColor: primary, fillOpacity: 0.22 * fade, interactive: false }).addTo(layer);
      if (m.heading !== null) {
        L.marker(at, { icon: arrowIcon(L, m.heading, primary, m.stale), interactive: false, keyboard: false, zIndexOffset: 900 }).addTo(layer);
      }
      L.circleMarker(at, {
        radius: 6.5,
        color: m.kind === "timetable" ? primary : card,
        weight: 2.5,
        opacity: fade,
        fillColor: m.kind === "timetable" ? card : primary,
        fillOpacity: fade,
      })
        .bindTooltip(
          m.kind === "timetable" ? "Where the timetable puts your train" : m.stale ? "You were here a few minutes ago" : "You are here",
          { direction: "top", offset: [0, -8], className: "abeona-map-label" },
        )
        .addTo(layer);
    }
    layoutLabels();
  }

  /**
   * Puts the stops' names where placeLabels finds room for them, as the
   * Android overlay does: beside the stop, clear of the route, the dots and
   * each other, inside the map. A name with no room but over another one is
   * hidden. Again after every move, as the room changes with the view.
   */
  function layoutLabels() {
    if (!map || !viewSet || labels.length === 0) return;
    const m = map;
    const size = m.getSize();
    const px = (lat: number, lon: number): ScreenPoint => {
      const p = m.latLngToContainerPoint([lat, lon]);
      return [p.x, p.y];
    };
    const lines = scene.lines.map((l) => l.points.map((p) => px(p[1], p[0])));
    const dots: [number, number, number][] = scene.stops.map((s) => [...px(s.lat, s.lon), dotReach(s)] as [number, number, number]);
    const marks: [number, number, number][] = [];
    if (scene.marker) marks.push([...px(scene.marker.lat, scene.marker.lon), 16]);
    if (scene.train) marks.push([...px(scene.train.lat, scene.train.lon), 15]);
    const inputs: LabelInput[] = [];
    for (const l of labels) {
      const el = l.name.getElement()?.firstElementChild as HTMLElement | null | undefined;
      if (!el) continue;
      const [x, y] = px(l.stop.lat, l.stop.lon);
      inputs.push({ id: l.i, x, y, width: el.offsetWidth, height: el.offsetHeight, gap: l.gap, rank: labelRank(l.stop), required: l.stop.highlight !== null, text: el.textContent ?? "" });
    }
    const places = new Map(placeLabels(inputs, { width: size.x, height: size.y, inset: 6, lines, dots, marks }).map((p) => [p.id, p]));
    for (const l of labels) {
      const el = l.name.getElement()?.firstElementChild as HTMLElement | null | undefined;
      if (!el) continue;
      const place = places.get(l.i);
      el.style.visibility = place ? "" : "hidden";
      if (!place) continue;
      const [x, y] = px(l.stop.lat, l.stop.lon);
      el.style.left = `${place.left - x}px`;
      el.style.top = `${place.top - y}px`;
    }
  }

  /** What the camera keeps in view: the moment's frame, the ride, or the trip. */
  function target(): Point[] {
    if (!live) return scene.whole;
    // "Now" is close up (on board here and the next stop) wherever the views can be
    // chosen; a map without them frames the moment, which on board is the whole
    // ride. Otherwise "Now" and "This ride" would look the same.
    if (view === "now") return full || expandable ? scene.close : scene.frame;
    return view === "ride" ? scene.ride : scene.whole;
  }

  /**
   * The room the camera keeps around the route, in px: enough for a name
   * above the top stop and below the bottom one, and full screen clear of the
   * controls (above them upright, beside them on a phone on its side) and the
   * close button.
   */
  function margins(): { topLeft: [number, number]; bottomRight: [number, number] } {
    // Under the view menu (12 + 32) with room for a name above the top stop.
    if (!full || !map) return { topLeft: [32, 60], bottomRight: [32, 40] };
    const size = map.getSize();
    const box = map.getContainer().getBoundingClientRect();
    const controls = controlsEl?.getBoundingClientRect();
    const below = controls ? controls.bottom - box.top : 120;
    const beside = controls ? box.right - controls.left : 280;
    if (size.x > size.y) return { topLeft: [80, 56], bottomRight: [beside + 32, 56] };
    return { topLeft: [48, below + 32], bottomRight: [48, 72] };
  }

  let lastKey = "";
  function fit(force = true) {
    const L = leaflet;
    if (!L || !map) return;
    const pts = target();
    if (pts.length === 0) return;
    // The same view, give or take 100 m: leave the camera be.
    const key = `${full}|${view}|${pts.map((p) => `${p[0].toFixed(3)},${p[1].toFixed(3)}`).join(";")}`;
    if (!force && key === lastKey) return;
    lastKey = key;
    const { topLeft, bottomRight } = margins();
    if (pts.length === 1) {
      // Centred in the room the margins leave.
      const offset = L.point((topLeft[0] - bottomRight[0]) / 2, (topLeft[1] - bottomRight[1]) / 2);
      const centre = map.unproject(map.project([pts[0][1], pts[0][0]], 15).subtract(offset), 15);
      map.setView(centre, 15, { animate: !force });
    } else {
      map.fitBounds(L.latLngBounds(pts.map((p) => [p[1], p[0]] as [number, number])), {
        paddingTopLeft: topLeft,
        paddingBottomRight: bottomRight,
        maxZoom: 15,
        animate: !force,
      });
    }
  }

  function ready(L: typeof import("leaflet"), created: import("leaflet").Map) {
    leaflet = L;
    map = created;
    layer = L.layerGroup().addTo(created);
    zoom = created.getZoom();
    created.on("zoomend", () => (zoom = created.getZoom()));
    created.on("moveend zoomend resize", layoutLabels);
    // A pan or pinch by hand stops following, until "Back to now".
    created.on("dragstart", () => {
      if (full) {
        following = false;
        touring = false;
      }
    });
    draw();
    fit();
    created.whenReady(() => {
      viewSet = true;
      layoutLabels();
    });
  }

  $effect(() => {
    // Redraw when the scene, the full-screen state or the zoom changes the names shown.
    void scene;
    void full;
    void zoom;
    draw();
  });

  $effect(() => {
    // The camera follows the moment, on the small map always and full screen while following.
    void scene;
    void view;
    if (full && !following) return;
    fit(false);
  });

  $effect(() => {
    // Opening or closing frames the view again; the view and the cycle carry over.
    if (!full) selected = null;
    following = true;
  });

  function choose(next: "now" | "ride" | "trip") {
    view = next;
    following = true;
    fit(false);
  }

  /** A view chosen by hand ends the tour. */
  function pick(next: "now" | "ride" | "trip") {
    touring = false;
    choose(next);
  }

  function cycle() {
    touring = true;
    choose(view);
  }

  /** Closes the menu a choice was made in. */
  function done(event: Event) {
    const menu = (event.currentTarget as HTMLElement).closest("details");
    if (menu) menu.open = false;
  }

  // Waiting at the station, changing and close to getting off, the cycle holds on "Now" to follow.
  const turns = $derived(viewsTakeTurns(moment, legs, legIndex, now));
  $effect(() => {
    if (!turns && untrack(() => touring && view !== "now")) choose("now");
  });

  $effect(() => {
    // Touring: the next view every TOUR_MS while the map is live (a still preview never tours).
    if (!touring || !live || !expandable || !turns) return;
    const order = ["now", "ride", "trip"] as const;
    const timer = setInterval(() => choose(order[(order.indexOf(view) + 1) % order.length]), TOUR_MS);
    return () => clearInterval(timer);
  });
</script>

{#snippet viewMenu(align: string)}
  <!-- The one control over the map: what it frames, and a menu to cycle or choose (Android: ViewMenu). -->
  <details class="dropdown {align}">
    <summary
      class="btn btn-sm list-none gap-1.5 rounded-full border-none bg-card pl-3 pr-2 shadow-card"
      aria-label={`Map view: ${viewLabel}${!following ? ", moved by hand" : touring ? ", cycling through the views" : ""}`}
    >
      {#if !following}
        <LocateFixed class="h-4 w-4" aria-hidden="true" />
      {:else if touring}
        <Repeat class="h-4 w-4 text-brand" aria-hidden="true" />
      {:else if view === "ride"}
        <TrainFront class="h-4 w-4" aria-hidden="true" />
      {:else if view === "trip"}
        <Route class="h-4 w-4" aria-hidden="true" />
      {:else}
        <LocateFixed class="h-4 w-4" aria-hidden="true" />
      {/if}
      <span class="t-meta font-semibold text-ink">{viewLabel}</span>
      <ChevronDown class="h-4 w-4" aria-hidden="true" />
    </summary>
    <ul class="menu dropdown-content z-[1002] mt-2 w-48 rounded-2xl bg-card p-2 shadow-card">
      <li>
        <button type="button" onclick={(e) => { done(e); cycle(); }}>
          <Repeat class="h-4 w-4" aria-hidden="true" /> Cycle views
          {#if touring}<Check class="ml-auto h-4 w-4 text-brand" aria-label="On" />{/if}
        </button>
      </li>
      <li class="my-1 h-px bg-base-300" aria-hidden="true"></li>
      {#each VIEWS as option (option.id)}
        <li>
          <button type="button" onclick={(e) => { done(e); pick(option.id); }}>
            {#if option.id === "now"}<LocateFixed class="h-4 w-4" aria-hidden="true" />{:else if option.id === "ride"}<TrainFront class="h-4 w-4" aria-hidden="true" />{:else}<Route class="h-4 w-4" aria-hidden="true" />{/if}
            {option.label}
            {#if !touring && view === option.id}<Check class="ml-auto h-4 w-4 text-brand" aria-label="Shown" />{/if}
          </button>
        </li>
      {/each}
    </ul>
  </details>
{/snippet}

<MapFrame class="h-72 rounded-3xl shadow-card sm:h-80 {klass}" label="the trip's map" onready={ready} fit={() => fit(true)} bind:full {expandable}>
  {#snippet preview()}
    {#if live}
      <div class="absolute left-3 top-3 z-[501]">{@render viewMenu("")}</div>
    {/if}
  {/snippet}
  {#snippet controls()}
    <div bind:this={controlsEl} class="absolute right-4 top-4 z-[1001] flex flex-col items-end gap-2" style="margin-top: env(safe-area-inset-top)">
      {#if live}
        {@render viewMenu("dropdown-end")}
      {/if}
      {#if !live && !following}
        <button type="button" class="btn btn-sm rounded-full bg-card shadow-card" onclick={() => choose(view)}>
          <LocateFixed class="h-4 w-4" aria-hidden="true" /> Recentre
        </button>
      {/if}
    </div>
    {#if selected}
      <!-- A tapped stop: its time and platform, in the row grid. -->
      <div class="absolute inset-x-4 bottom-4 z-[1001] rounded-3xl bg-card p-4 shadow-card sm:left-auto sm:w-96" style="margin-bottom: env(safe-area-inset-bottom)" role="dialog" aria-label={selected.name}>
        <div class="flex items-center gap-3">
          <span class="t-title w-14 shrink-0 tabular text-ink">
            {#if selected.planned || selected.current}
              <ShiftedTime planned={selected.planned} current={selected.current} />
            {/if}
          </span>
          <div class="min-w-0 flex-1">
            <p class="t-title truncate text-ink">{selected.name}</p>
            {#if selected.stopsAway !== null}
              <p class="t-meta">{selected.stopsAway === 1 ? "Next stop" : `${selected.stopsAway} stops`}</p>
            {:else if selected.passed}
              <p class="t-meta">Passed</p>
            {/if}
          </div>
          {#if selected.platform || selected.plannedPlatform}
            <PlatformBox planned={selected.plannedPlatform} current={selected.platform} />
          {/if}
          <button type="button" class="btn btn-ghost btn-circle btn-sm" aria-label="Close" onclick={() => (selected = null)}><X class="h-5 w-5" /></button>
        </div>
      </div>
    {/if}
  {/snippet}
</MapFrame>

<style>
  :global(.abeona-map-arrow),
  :global(.abeona-map-train),
  :global(.abeona-map-name) {
    background: none;
    border: none;
  }
  /* A name's box sits at its stop; layoutLabels moves it by its left and top. */
  :global(.abeona-map-name) {
    width: 0 !important;
    height: 0 !important;
  }
  /*
   * A stop's name: text with a halo in the map's tone, like the map's own
   * names but in the app's type and ink; the stop that matters now as a
   * burgundy chip (abeona-design.md §4, Map).
   */
  :global(.abeona-stop-name) {
    position: absolute;
    white-space: nowrap;
    padding: 0 2px;
    font-size: 0.75rem;
    line-height: 1rem;
    font-weight: 600;
    letter-spacing: 0.01em;
    color: var(--ab-ink);
    text-shadow:
      0 0 2px var(--halo),
      1px 1px 0 var(--halo),
      -1px -1px 0 var(--halo),
      1px -1px 0 var(--halo),
      -1px 1px 0 var(--halo),
      0 0 4px var(--halo);
  }
  :global(.abeona-stop-name-strong) {
    padding: 1px 8px;
    border-radius: 999px;
    color: var(--color-primary-content);
    background: var(--color-primary);
    text-shadow: none;
    box-shadow: 0 1px 4px rgb(0 0 0 / 0.25);
  }
  :global(.abeona-stop-name-passed) {
    opacity: 0.6;
  }
</style>
