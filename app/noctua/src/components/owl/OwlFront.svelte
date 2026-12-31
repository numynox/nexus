<!--
  The owl's weather in front of it: rain, snow, gusts with leaves blown past,
  the low fog, and what flies near — fireflies on a midsummer night, a
  brimstone butterfly by day. Falling things start just above the panel's
  top ([view]) and fade out towards its edges, so no box ever shows. The
  Android app's drawWeatherFront draws the same, from the same seeds.
-->
<script lang="ts">
  import {
    BLOWN,
    BUTTERFLY,
    BUTTERFLY_REST,
    FIREFLIES,
    FOG_FRONT,
    fallFrom,
    GUSTS,
    gustPath,
    RAIN,
    SNOW,
  } from "../../lib/owlArt";
  import { hex, leafColor, type OwlDay } from "../../lib/owlYear";
  import OwlShapes from "./OwlShapes.svelte";

  interface Props {
    day: OwlDay;
    night: boolean;
    reduced: boolean;
    view: { x: number; y: number; width: number; height: number };
    reaction: { kind: string; key: number } | null;
  }

  let { day, night, reduced, view, reaction }: Props = $props();
  const uid = $props.id();

  const visitor = $derived(night ? day.nightVisitor : day.dayVisitor);
  const windy = $derived(day.weather === "wind" || day.weather === "storm");
  const rain = $derived(day.weather === "rain" || day.weather === "storm");
  const fall = $derived(fallFrom(view.y));
  /** Leaves to blow past: the season's own colour, none on a bare winter branch. */
  const blown = $derived(windy && (day.leaves > 0.02 || (day.dayOfYear > 270 && day.dayOfYear < 335)) ? BLOWN : []);
  /** Tapped, the butterfly settles on the owl's head a while, then wanders off again. */
  let settling = $state(false);
  $effect(() => {
    if (reaction?.kind !== "butterfly") return;
    settling = true;
    const timer = setTimeout(() => (settling = false), 3_000);
    return () => clearTimeout(timer);
  });
</script>

<defs>
  <radialGradient id="{uid}-fog">
    <stop offset="0" stop-color="var(--owl-fog)" stop-opacity="1" />
    <stop offset="1" stop-color="var(--owl-fog)" stop-opacity="0" />
  </radialGradient>
  <radialGradient id="{uid}-firefly">
    <stop offset="0" stop-color="var(--owl-firefly)" stop-opacity=".6" />
    <stop offset="1" stop-color="var(--owl-firefly)" stop-opacity="0" />
  </radialGradient>
  <linearGradient id="{uid}-fx" x1="0" x2="1" y1="0" y2="0">
    <stop offset="0" stop-color="#000" /><stop offset=".1" stop-color="#fff" />
    <stop offset=".9" stop-color="#fff" /><stop offset="1" stop-color="#000" />
  </linearGradient>
  <linearGradient id="{uid}-fy" x1="0" x2="0" y1="0" y2="1">
    <stop offset="0" stop-color="#000" /><stop offset=".12" stop-color="#fff" />
    <stop offset=".9" stop-color="#fff" /><stop offset="1" stop-color="#000" />
  </linearGradient>
  <mask id="{uid}-mx" maskUnits="userSpaceOnUse" x={view.x} y={view.y} width={view.width} height={view.height}>
    <rect x={view.x} y={view.y} width={view.width} height={view.height} fill="url(#{uid}-fx)" />
  </mask>
  <mask id="{uid}-my" maskUnits="userSpaceOnUse" x={view.x} y={view.y} width={view.width} height={view.height}>
    <rect x={view.x} y={view.y} width={view.width} height={view.height} fill="url(#{uid}-fy)" />
  </mask>
</defs>

<g class="owl-front" class:still={reduced} mask="url(#{uid}-mx)">
  <g mask="url(#{uid}-my)">
    {#if rain}
      {#each RAIN as drop, i (i)}
        <line
          class="fall"
          style="--fall:{fall.length}px;--dx:{-0.06 * fall.length}px;animation-duration:{drop.duration}s;animation-delay:-{(drop.phase * drop.duration).toFixed(2)}s"
          transform={reduced ? `translate(${(-0.06 * fall.length * drop.phase).toFixed(1)} ${(fall.length * drop.phase).toFixed(1)})` : undefined}
          x1={drop.x}
          y1={fall.top}
          x2={drop.x - 2.6}
          y2={fall.top + 12}
          stroke="var(--owl-rain)"
          stroke-opacity={drop.opacity}
          stroke-width="1.1"
          stroke-linecap="round"
        />
      {/each}
    {/if}

    {#if day.weather === "snow"}
      {#each SNOW as flake, i (i)}
        {@const duration = windy ? 6 : flake.duration}
        {@const dx = windy ? -0.4 * fall.length : 0}
        <g
          class="fall"
          style="--fall:{fall.length}px;--dx:{dx}px;animation-duration:{duration}s;animation-delay:-{(flake.phase * duration).toFixed(2)}s"
          transform={reduced ? `translate(${(dx * flake.phase).toFixed(1)} ${(fall.length * flake.phase).toFixed(1)})` : undefined}
        >
          <g class="sway" style="animation-delay:-{(flake.sway * 2.6).toFixed(2)}s">
            <circle cx={flake.x} cy={fall.top} r={flake.r} fill="var(--owl-flake)" opacity={flake.opacity} />
          </g>
        </g>
      {/each}
    {/if}

    {#if windy}
      {#each GUSTS as y, i (y)}
        <path class="gust" style="animation-delay:-{(i * 1.4).toFixed(1)}s" d={gustPath(y)} stroke="var(--owl-wind)" stroke-width="1.4" fill="none" stroke-linecap="round" />
      {/each}
      {#each reduced ? [] : blown as leaf, i (i)}
        <g transform="translate(0 {leaf.y.toFixed(0)})">
          <g class="blow" style="animation-delay:-{(leaf.phase * 7).toFixed(2)}s">
            <g class="spin">
              <path d="M 0 0 C 4 -6 12 -7 18 0 C 12 7 4 6 0 0 Z" transform="scale(1.2)" fill={hex(leafColor(day.dayOfYear + leaf.jitter * 30, false))} />
            </g>
          </g>
        </g>
      {/each}
    {/if}

    {#if day.weather === "fog"}
      <g class="fog">
        <ellipse cx={FOG_FRONT[0]} cy={FOG_FRONT[1]} rx={FOG_FRONT[2]} ry={FOG_FRONT[3]} fill="url(#{uid}-fog)" />
      </g>
    {/if}

    {#if night && visitor === "fireflies"}
      {#key reaction?.kind === "fireflies" ? reaction.key : 0}
        <g data-tap="fireflies" class:flash-all={reaction?.kind === "fireflies"}>
          {#each FIREFLIES as fly, i (i)}
            <g transform="translate({fly.x.toFixed(0)} {fly.y.toFixed(0)})">
              <g class="drift" style="animation-duration:{fly.drift.toFixed(1)}s;animation-delay:-{(fly.phase * fly.drift).toFixed(2)}s">
                <g class="glow" style="animation-duration:{fly.blink.toFixed(1)}s;animation-delay:-{(fly.phase * fly.blink).toFixed(2)}s">
                  <circle r="9" fill="url(#{uid}-firefly)" />
                  <circle r="1.7" fill="var(--owl-firefly)" />
                </g>
                <circle r="16" fill="transparent" />
              </g>
            </g>
          {/each}
        </g>
      {/key}
    {/if}
  </g>
</g>

{#if !night && visitor === "butterfly"}
  {#if settling}
    {#key reaction?.key}
      <g class="settled" transform="translate({BUTTERFLY_REST.x} {BUTTERFLY_REST.y}) rotate(-20)">
        <g class="flap-x slow"><OwlShapes shapes={BUTTERFLY[0].shapes} /></g>
        <OwlShapes shapes={BUTTERFLY[1].shapes} />
      </g>
    {/key}
  {:else}
    <g transform="translate(110 240)" class:still={reduced} data-tap="butterfly">
      <g class="bx">
        <g class="by">
          <g class="flap-x"><OwlShapes shapes={BUTTERFLY[0].shapes} /></g>
          <OwlShapes shapes={BUTTERFLY[1].shapes} />
          <circle r="16" fill="transparent" />
        </g>
      </g>
    </g>
  {/if}
{/if}

<style>
  .fall {
    animation: fall 1s linear infinite;
  }
  @keyframes fall {
    from { transform: translate(0, 0); }
    to { transform: translate(var(--dx), var(--fall)); }
  }
  .sway {
    animation: sway 2.6s ease-in-out infinite alternate;
  }
  @keyframes sway {
    from { transform: translateX(-7px); }
    to { transform: translateX(7px); }
  }
  .gust {
    stroke-dasharray: 60 260;
    animation: gust 4.2s linear infinite;
  }
  @keyframes gust {
    from { stroke-dashoffset: 320; opacity: 0; }
    30% { opacity: 1; }
    to { stroke-dashoffset: 0; opacity: 0; }
  }
  .blow {
    animation: blow 7s linear infinite;
  }
  @keyframes blow {
    from { transform: translate(430px, 0); }
    to { transform: translate(-90px, 90px); }
  }
  .spin {
    transform-box: fill-box;
    transform-origin: 50% 50%;
    animation: spin 1.4s linear infinite;
  }
  @keyframes spin {
    to { transform: rotate(360deg) scaleY(0.6); }
  }
  .fog {
    animation: fog 31s ease-in-out infinite alternate-reverse;
  }
  @keyframes fog {
    from { transform: translateX(-34px); }
    to { transform: translateX(34px); }
  }
  .drift {
    animation: drift 6s ease-in-out infinite alternate;
  }
  @keyframes drift {
    from { transform: translateY(-24px); }
    to { transform: translateY(22px); }
  }
  .glow {
    animation: glow 3s ease-in-out infinite;
  }
  @keyframes glow {
    0%, 100% { opacity: 0.1; }
    45%, 60% { opacity: 1; }
  }
  .flash-all .glow {
    animation: lit 1.5s ease-out 1;
  }
  @keyframes lit {
    0%, 70% { opacity: 1; }
    100% { opacity: 0.1; }
  }
  [data-tap] {
    cursor: pointer;
  }
  .bx {
    animation: bx 7.3s ease-in-out infinite alternate;
  }
  @keyframes bx {
    from { transform: translateX(-70px); }
    to { transform: translateX(70px); }
  }
  .by {
    animation: by 3.1s ease-in-out infinite alternate;
  }
  @keyframes by {
    from { transform: translateY(-24px); }
    to { transform: translateY(22px); }
  }
  .flap-x {
    transform-box: fill-box;
    transform-origin: 50% 50%;
    animation: flap-x 0.22s ease-in-out infinite alternate;
  }
  .flap-x.slow {
    animation-duration: 0.9s;
  }
  @keyframes flap-x {
    to { transform: scaleX(0.25); }
  }
  .settled {
    animation: settle 0.5s ease-out;
  }
  @keyframes settle {
    from { opacity: 0; }
  }
  .still :global(*),
  .still {
    animation: none !important;
  }
</style>
