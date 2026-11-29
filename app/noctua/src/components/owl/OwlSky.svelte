<!--
  The owl's sky behind the branch, on top of the moon or sun: the day's
  clouds and fog, a far storm, New Year's fireworks, and the visitors that
  fly — a bat crossing, a moth round the moon. lib/owlYear.ts says what
  comes when; the Android app's drawWeatherBack and drawSkyVisitors draw the
  same. Everything fades out towards the panel's edges ([view]), so no box
  ever shows on the page's own background.
-->
<script lang="ts">
  import { MOON } from "../../lib/nightSky";
  import {
    BAT,
    BATS,
    BOLT,
    BURSTS,
    burstRays,
    CLOUD,
    CLOUDS_FAIR,
    CLOUDS_WET,
    FOG_BACK,
    BAT_START,
    MOTH,
  } from "../../lib/owlArt";
  import type { OwlDay } from "../../lib/owlYear";
  import OwlShapes from "./OwlShapes.svelte";

  interface Props {
    day: OwlDay;
    night: boolean;
    reduced: boolean;
    /** The part of the scene the panel shows, in scene units. */
    view: { x: number; y: number; width: number; height: number };
    /** The last tap on something here: what, and when (a fresh key replays it). */
    reaction: { kind: string; key: number } | null;
  }

  let { day, night, reduced, view, reaction }: Props = $props();
  const uid = $props.id();

  const wet = $derived(["rain", "storm", "snow"].includes(day.weather));
  const visitor = $derived(night ? day.nightVisitor : day.dayVisitor);
  const bats = $derived(
    night && day.marked === "halloween" ? BATS : night && visitor === "bat" ? BATS.slice(0, 1) : [],
  );
  /** The bat's path as keyframe points: a dip across the sky, from beyond the right edge to beyond the left. */
  const batStyle = (y: number, phase: number) =>
    [0, 0.25, 0.5, 0.75, 1]
      .map((p, i) => `--y${i}:${(y - 60 * Math.sin(Math.PI * p) + 10 * p).toFixed(1)}px`)
      .join(";") + `;animation-delay:-${(((phase + BAT_START) % 1) * 9).toFixed(2)}s`;
</script>

<defs>
  <radialGradient id="{uid}-fog">
    <stop offset="0" stop-color="var(--owl-fog)" stop-opacity="1" />
    <stop offset="1" stop-color="var(--owl-fog)" stop-opacity="0" />
  </radialGradient>
  <radialGradient id="{uid}-flash">
    <stop offset="0" stop-color="var(--owl-bolt)" stop-opacity=".22" />
    <stop offset="1" stop-color="var(--owl-bolt)" stop-opacity="0" />
  </radialGradient>
  <linearGradient id="{uid}-fx" x1="0" x2="1" y1="0" y2="0">
    <stop offset="0" stop-color="#000" /><stop offset=".1" stop-color="#fff" />
    <stop offset=".9" stop-color="#fff" /><stop offset="1" stop-color="#000" />
  </linearGradient>
  <linearGradient id="{uid}-fy" x1="0" x2="0" y1="0" y2="1">
    <stop offset="0" stop-color="#000" /><stop offset=".1" stop-color="#fff" /><stop offset="1" stop-color="#fff" />
  </linearGradient>
  <mask id="{uid}-mx" maskUnits="userSpaceOnUse" x={view.x} y={view.y} width={view.width} height={view.height}>
    <rect x={view.x} y={view.y} width={view.width} height={view.height} fill="url(#{uid}-fx)" />
  </mask>
  <mask id="{uid}-my" maskUnits="userSpaceOnUse" x={view.x} y={view.y} width={view.width} height={view.height}>
    <rect x={view.x} y={view.y} width={view.width} height={view.height} fill="url(#{uid}-fy)" />
  </mask>
</defs>

<g class="owl-sky" class:still={reduced} mask="url(#{uid}-mx)">
  <g mask="url(#{uid}-my)">
    {#if day.weather === "cloudy" || wet}
      <g class="drift">
        {#each wet ? CLOUDS_WET : CLOUDS_FAIR as [x, y, s] (`${x}-${y}`)}
          <path
            d={CLOUD}
            transform="translate({x} {y}) scale({s})"
            fill={wet && day.weather !== "snow" ? "var(--owl-cloud-rain)" : "var(--owl-cloud)"}
          />
        {/each}
      </g>
    {/if}

    {#if day.weather === "storm"}
      <g class="flash">
        <circle cx="90" cy="70" r="170" fill="url(#{uid}-flash)" />
        <path d={BOLT} stroke="var(--owl-bolt)" stroke-width="2.4" fill="none" stroke-linejoin="round" stroke-linecap="round" />
      </g>
    {/if}

    {#if day.weather === "fog"}
      {#each FOG_BACK as [x, y, rx, ry], i (i)}
        <g class="fog" style="animation-duration:{i ? 22 : 27}s">
          <ellipse cx={x} cy={y} {rx} {ry} fill="url(#{uid}-fog)" />
        </g>
      {/each}
    {/if}

    {#if night && day.marked === "newyear"}
      {#each BURSTS as [x, y, colour], i (i)}
        <g class="burst" style="transform-origin:{x}px {y}px;animation-delay:{(i * 1.2).toFixed(1)}s">
          <path d={burstRays(x, y)} stroke={colour} stroke-width="1.6" stroke-linecap="round" />
          <circle cx={x} cy={y} r="2" fill={colour} />
        </g>
      {/each}
    {/if}

    {#each bats as [y, scale, phase], i (i)}
      <g class="cross" style={batStyle(y, phase)} data-tap="bat">
        {#key reaction?.kind === "bat" ? reaction.key : 0}
          <g class:swoop={reaction?.kind === "bat"}>
            <g transform="scale({scale})">
              <g class="flap-y"><OwlShapes shapes={BAT[0].shapes} /></g>
              <OwlShapes shapes={BAT[1].shapes} />
              <circle r="14" fill="transparent" />
            </g>
          </g>
        {/key}
      </g>
    {/each}

    {#if night && visitor === "moth"}
      <g class="orbit" style="transform-origin:{MOON.x}px {MOON.y}px" data-tap="moth">
        {#key reaction?.kind === "moth" ? reaction.key : 0}
          <g transform="translate({MOON.x + 36} {MOON.y})">
            <g class:dart={reaction?.kind === "moth"}>
              <g class="flap-x" style="animation-duration:.12s"><OwlShapes shapes={MOTH[0].shapes} /></g>
              <OwlShapes shapes={MOTH[1].shapes} />
              <circle r="12" fill="transparent" />
            </g>
          </g>
        {/key}
      </g>
    {/if}
  </g>
</g>

<style>
  .drift {
    animation: drift 38s ease-in-out infinite alternate;
  }
  @keyframes drift {
    from { transform: translateX(14px); }
    to { transform: translateX(-22px); }
  }
  .flash {
    opacity: 0;
    animation: flash 11s linear infinite;
  }
  @keyframes flash {
    0%, 88%, 89.6%, 91%, 92.2%, 100% { opacity: 0; }
    88.6%, 91.5% { opacity: 1; }
  }
  .fog {
    animation: fog 22s ease-in-out infinite alternate;
  }
  @keyframes fog {
    from { transform: translateX(-34px); }
    to { transform: translateX(34px); }
  }
  .burst {
    opacity: 0;
    animation: burst 4.8s ease-out infinite;
  }
  @keyframes burst {
    0% { transform: scale(0.15); opacity: 0; }
    4% { opacity: 1; }
    34% { transform: scale(1); opacity: 0.9; }
    50%, 100% { transform: scale(1.08); opacity: 0; }
  }
  .cross {
    animation: cross 9s linear infinite;
    cursor: pointer;
  }
  @keyframes cross {
    0% { transform: translate(420px, var(--y0)); }
    25% { transform: translate(295px, var(--y1)); }
    50% { transform: translate(170px, var(--y2)); }
    75% { transform: translate(45px, var(--y3)); }
    100% { transform: translate(-80px, var(--y4)); }
  }
  .flap-y {
    transform-box: fill-box;
    transform-origin: 50% 60%;
    animation: flap-y 0.16s ease-in-out infinite alternate;
  }
  @keyframes flap-y {
    to { transform: scaleY(-0.5); }
  }
  .flap-x {
    transform-box: fill-box;
    transform-origin: 50% 50%;
    animation: flap-x 0.22s ease-in-out infinite alternate;
  }
  @keyframes flap-x {
    to { transform: scaleX(0.25); }
  }
  .orbit {
    animation: orbit 5s linear infinite;
    cursor: pointer;
  }
  @keyframes orbit {
    to { transform: rotate(360deg); }
  }
  .swoop {
    animation: swoop 1.2s ease-in-out;
  }
  @keyframes swoop {
    50% { transform: translate(-10px, 50px); }
  }
  .dart {
    animation: dart 1s ease-in-out;
  }
  @keyframes dart {
    50% { transform: translateX(34px); }
  }
  /* Animations off: a still sky, the bat parked mid-crossing. */
  .still .cross {
    transform: translate(195px, var(--y2));
  }
  .still :global(*),
  .still {
    animation: none !important;
  }
  .still .flash {
    opacity: 0;
  }
  .still .burst {
    opacity: 0.8;
  }
</style>
