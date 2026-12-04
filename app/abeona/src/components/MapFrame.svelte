<script lang="ts">
  /**
   * A Leaflet map on the basemap, as a still preview: it takes no gestures, so
   * it never steals a scroll or a swipe. A tap opens it full screen, where it
   * pans and zooms until it is closed (✕ or Escape). The same map instance
   * moves between the two, so nothing is drawn twice. Android's TripMap.kt
   * behaves the same.
   */
  import "leaflet/dist/leaflet.css";
  import { Maximize2, X } from "lucide-svelte";
  import { onMount, type Snippet } from "svelte";
  import { BASEMAP_LABEL_OPACITY, basemap, isDarkTheme } from "../lib/basemap";

  type Leaflet = typeof import("leaflet");

  interface Props {
    /** Size and shape of the preview, e.g. "h-72 rounded-3xl". */
    class?: string;
    /** What the map shows, for the button that opens it. */
    label: string;
    /** Called once the map exists: add layers and draw. */
    onready: (L: Leaflet, map: import("leaflet").Map) => void;
    /** Fit the camera to what is drawn; called again after each resize. */
    fit: () => void;
    /** Full screen or not; bind to know (the trip map names every stop full screen). */
    full?: boolean;
    /** Over the full-screen map: the trip map's view menu and stop sheet. */
    controls?: Snippet;
    /** Over the small map, above the button that opens it: the trip map's view menu. */
    preview?: Snippet;
    /** False: a still picture that never opens full screen (the alternatives sheet's preview). */
    expandable?: boolean;
  }

  let { class: frameClass = "", label, onready, fit, full = $bindable(false), controls, preview, expandable = true }: Props = $props();

  let container: HTMLDivElement | undefined = $state();
  let map: import("leaflet").Map | null = null;
  let zoom: import("leaflet").Control.Zoom | null = null;

  const HANDLERS = ["dragging", "touchZoom", "doubleClickZoom", "scrollWheelZoom", "boxZoom", "keyboard"] as const;

  function setInteractive(on: boolean) {
    if (!map) return;
    for (const name of HANDLERS) {
      const handler = map[name];
      if (on) handler.enable();
      else handler.disable();
    }
    if (on) zoom?.addTo(map);
    else zoom?.remove();
  }

  function open() {
    full = true;
  }

  function close() {
    full = false;
  }

  onMount(() => {
    let disposed = false;
    let themes: MutationObserver | null = null;
    let sizes: ResizeObserver | null = null;
    void (async () => {
      const L = await import("leaflet");
      if (disposed || !container || map) return;
      map = L.map(container, { zoomControl: false, attributionControl: true });
      zoom = L.control.zoom({ position: "bottomright" });
      // The tiles follow the theme: dark tiles in a dark theme, swapped when it changes.
      let dark = isDarkTheme();
      const b = basemap(dark);
      const tiles = L.tileLayer(b.url, { attribution: b.attribution, subdomains: b.subdomains, maxZoom: b.maxZoom }).addTo(map);
      // The place names over the land, faded, and still under the route (overlayPane).
      const names = b.labels ? L.tileLayer(b.labels, { subdomains: b.subdomains, maxZoom: b.maxZoom, opacity: BASEMAP_LABEL_OPACITY }).addTo(map) : null;
      const pane = map.getPane("tilePane");
      if (pane) pane.style.filter = b.filter;
      themes = new MutationObserver(() => {
        if (isDarkTheme() === dark) return;
        dark = !dark;
        const next = basemap(dark);
        tiles.setUrl(next.url);
        if (names && next.labels) names.setUrl(next.labels);
        if (pane) pane.style.filter = next.filter;
      });
      themes.observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme", "class"] });
      setInteractive(false);
      onready(L, map);
      // The frame changes size without the page asking: a phone turned
      // sideways puts the map in its own pane, as tall as the window.
      let last = { w: container.clientWidth, h: container.clientHeight };
      sizes = new ResizeObserver(() => {
        if (!container || (container.clientWidth === last.w && container.clientHeight === last.h)) return;
        last = { w: container.clientWidth, h: container.clientHeight };
        map?.invalidateSize();
        fit();
      });
      sizes.observe(container);
    })();
    return () => {
      disposed = true;
      themes?.disconnect();
      sizes?.disconnect();
      map?.remove();
      map = null;
      zoom = null;
    };
  });

  $effect(() => {
    const on = full;
    setInteractive(on);
    // The container changed size: let Leaflet measure it, then fit again.
    requestAnimationFrame(() => {
      map?.invalidateSize();
      fit();
    });
    if (!on) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") close();
    };
    window.addEventListener("keydown", onKey);
    document.body.style.overflow = "hidden";
    return () => {
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = "";
    };
  });
</script>

<!-- Isolated: Leaflet's panes stack at z-index 400 and up, which would otherwise rise above the ticket and the sheets. -->
<div class={full ? "fixed inset-0 z-[1000] bg-well" : `relative isolate overflow-hidden bg-well ${frameClass}`}>
  <div class="map-frame h-full w-full" bind:this={container}></div>
  {#if full}
    <button
      type="button"
      class="btn btn-circle absolute left-4 top-4 z-[1001] bg-card shadow-card"
      style="margin-top: env(safe-area-inset-top)"
      aria-label="Close the map"
      onclick={close}
    >
      <X class="h-5 w-5" />
    </button>
    {@render controls?.()}
  {:else if expandable}
    <!-- Over the map, which would otherwise take the touch itself. -->
    <button type="button" class="absolute inset-0 z-[500] cursor-zoom-in" aria-label={`Open ${label} full screen`} onclick={open}>
      <span class="absolute right-3 top-3 grid h-9 w-9 place-items-center rounded-full bg-card/90 text-ink shadow-card">
        <Maximize2 class="h-4 w-4" />
      </span>
    </button>
    {@render preview?.()}
  {/if}
</div>

<style>
  .map-frame :global(.leaflet-container) {
    font: inherit;
    background: var(--ab-well);
  }
  /* Between tiles the browser can leave a hairline of the background: in a dark theme it is the dark map's own tone, so no seam shows. */
  :global(.dark) .map-frame :global(.leaflet-container),
  :global([data-theme="abeona-dark"]) .map-frame :global(.leaflet-container) {
    background: #262624;
  }
  .map-frame :global(.abeona-map-label) {
    border: none;
    border-radius: 999px;
    padding: 2px 10px;
    font-size: 0.75rem;
    font-weight: 600;
    color: var(--ab-ink);
    background: var(--ab-card);
    box-shadow: 0 2px 8px rgb(0 0 0 / 0.12);
  }
  .map-frame :global(.abeona-map-label::before) {
    display: none;
  }
  .map-frame :global(.leaflet-control-zoom) {
    border: none;
    box-shadow: 0 2px 8px rgb(0 0 0 / 0.12);
    border-radius: 999px;
    overflow: hidden;
  }
</style>
