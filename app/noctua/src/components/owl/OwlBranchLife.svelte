<!--
  What sits on the owl's branch besides the owl and its leaves: the season's
  buds, blossom and acorns, a marked day's trimmings, and the visitors that
  perch — squirrel, robin, blue tit, snail, ladybird, a spider's web. Each
  thing rides the branch as it bends: NightOwl sets --bend on the scene, and
  each moves by how much the branch sags where it sits (sag). The Android
  app's drawBranchLife draws the same.
-->
<script lang="ts">
  import { untrack } from "svelte";
  import {
    ACORN,
    ACORN_XS,
    BAUBLE,
    BIRD_X,
    BLUE_TIT,
    blossoms,
    BOOT,
    BOOT_X,
    egg,
    EGGS,
    flower,
    LADYBIRD,
    ladybirdPlace,
    LEAF_POSITIONS,
    lights,
    PUMPKIN,
    PUMPKIN_FACE,
    PUMPKIN_X,
    ROBIN,
    sag,
    SNOW_LIFT,
    SNAIL,
    snailX,
    SQUIRREL,
    SQUIRREL_X,
    TAIL_SNOW,
    TWIG_X,
    twigEnd,
    topOf,
    underOf,
    WEB_CENTRE,
    WEB_ANCHORS,
    webPath,
    webShoot,
  } from "../../lib/owlArt";
  import { keyframes, SPIDER_BODY, SPIDER_HOME, SPIDER_LEGS, spiderAt, stride } from "../../lib/owlSpider";
  import { isWinter, LEAF_SLOTS, season, tipTaken, type OwlDay } from "../../lib/owlYear";
  import OwlShapes from "./OwlShapes.svelte";

  interface Props {
    day: OwlDay;
    night: boolean;
    reduced: boolean;
    /** The hour of the day, for how far the snail has come. */
    hour: number;
    reaction: { kind: string; key: number } | null;
  }

  let { day, night, reduced, hour, reaction }: Props = $props();
  const uid = $props.id();

  const s = $derived(season(day.dayOfYear));
  const visitor = $derived(night ? day.nightVisitor : day.dayVisitor);
  /** Rides the branch at [x] as it bends under the owl. */
  const ride = (x: number) => `transform: translateY(calc(var(--bend, 0) * ${sag(x).toFixed(3)}px))`;
  const keyOf = (kind: string) => (reaction?.kind === kind ? reaction.key : 0);
  const acts = (kind: string) => reaction?.kind === kind;

  const end = twigEnd();
  const flowers = $derived(s.blossom > 0 ? blossoms().map((at, i) => ({ at, i })).filter(({ i }, _, all) => i / all.length < s.blossom + 0.15 && !((i === 3 || i === 4) && tipTaken(visitor))) : []);
  const string = $derived(day.marked === "christmas" ? lights(0) : null);
  const ladybird = $derived(ladybirdPlace(day));
  const lift = $derived(day.snowLies ? SNOW_LIFT : 0);
  /** How far the web's middle is off its place while it quivers after a tap; the threads stay tied to the wood. */
  let quiver = $state(0);
  /** The web's spider, on its rounds or answering the last tap. */
  let spider = $state.raw(SPIDER_HOME);
  const tapped = $derived(keyOf("web"));
  $effect(() => {
    if (reduced || visitor !== "web") return;
    const from = untrack(() => spider);
    const start = performance.now();
    let frame = requestAnimationFrame(function step(now) {
      const t = Math.max(0, now - start) / 1000;
      quiver = tapped ? keyframes(t / 1.4, [[0, 0], [0.15, 5], [0.35, -4], [0.6, 2], [1, 0]]) : 0;
      const next = spiderAt(t, tapped ? t : null, from);
      if (next.out !== spider.out || next.angle !== spider.angle) spider = next;
      frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  });
  const webY = $derived(WEB_CENTRE.y + quiver);
  const threads = $derived(visitor === "web" ? webPath(webY) : "");
  const snailAt = $derived(snailX(hour));
  /** In winter the web is rimed with frost instead of dew. */
  const frosted = $derived(isWinter(day.month));
</script>

<defs>
  <radialGradient id="{uid}-glow">
    <stop offset="0" stop-color="#ffb34d" stop-opacity=".45" />
    <stop offset="1" stop-color="#ffb34d" stop-opacity="0" />
  </radialGradient>
</defs>

<g class="owl-branch-life" class:still={reduced}>
  <!-- Buds, each until its leaf is out -->
  {#if s.buds > 0 && day.leaves < 0.3}
    {#each LEAF_SLOTS.filter((slot) => slot.order <= 0.7 && day.leaves <= slot.order) as slot, i (i)}
      {@const at = LEAF_POSITIONS[LEAF_SLOTS.indexOf(slot)]}
      <g style={ride(slot.twig ? TWIG_X : at.x)}>
        <ellipse
          cx={at.x}
          cy={at.y}
          rx={2.2 * (0.5 + s.buds * 0.9)}
          ry={1.5 * (0.5 + s.buds * 0.9)}
          fill="#8fae5a"
          transform="rotate({slot.angle} {at.x} {at.y})"
        />
      </g>
    {/each}
  {/if}

  {#each flowers as { at: [x, y, size], i } (i)}
    <g style={ride(i < 3 ? TWIG_X : x)}>
      <g transform="translate({x} {y}) scale({(size * (0.6 + 0.4 * s.blossom)).toFixed(2)})">
        <OwlShapes shapes={flower(i * 23)} />
      </g>
    </g>
  {/each}

  {#if s.acorns && !day.marked}
    {#each webShoot(day) ? [] : ACORN_XS as x (x)}
      <g style={ride(x)}><g transform="translate({x} {underOf(x) - 1})"><OwlShapes shapes={ACORN} /></g></g>
    {/each}
  {/if}

  {#if visitor === "web"}
    <g style={ride(WEB_CENTRE.x)} data-tap="web">
      <!-- An icy edge first, or white frost would vanish on a light theme. -->
      {#if frosted}<path d={threads} stroke="var(--owl-snow-edge)" stroke-width="1.6" stroke-linejoin="round" fill="none" />{/if}
      <path
        d={threads}
        stroke={frosted ? "var(--owl-snow)" : "var(--owl-web)"}
        stroke-opacity={frosted ? 0.85 : 1}
        stroke-width={frosted ? 0.9 : 0.6}
        fill="none"
      />
      {#each WEB_ANCHORS as [ax, ay], i (i)}
        {#each [0.38, 0.74] as f, j (j)}
          <circle
            class="glint"
            style="animation-delay:-{(i * 0.7 + j).toFixed(1)}s"
            cx={WEB_CENTRE.x + (ax - WEB_CENTRE.x) * f}
            cy={webY + (ay - webY) * f}
            r={frosted ? 1.3 : 1}
            fill={frosted ? "var(--owl-snow)" : "var(--owl-star)"}
            stroke={frosted ? "var(--owl-snow-edge)" : "none"}
            stroke-width=".5"
          />
        {/each}
      {/each}
      {#if spider.out > 0}
        {@const [hx, hy] = WEB_ANCHORS[0]}
        <!-- Out from under the bark, rather than there at once. -->
        <g
          transform="translate({(hx + (WEB_CENTRE.x - hx) * spider.out).toFixed(2)} {(hy + (webY - hy) * spider.out).toFixed(2)}) rotate({spider.angle.toFixed(1)})"
          opacity={Math.min(1, spider.out * 8)}
        >
          {#each SPIDER_LEGS as legs, i (i)}
            <g transform="rotate({((i === 0 ? 1 : -1) * stride(spider.out)).toFixed(1)})"><OwlShapes shapes={[legs]} /></g>
          {/each}
          <OwlShapes shapes={SPIDER_BODY} />
        </g>
      {/if}
      <circle cx={WEB_CENTRE.x} cy={WEB_CENTRE.y - 4} r="22" fill="transparent" />
    </g>
  {/if}

  <!-- Marked days -->
  {#if string}
    <g style={ride(120)} data-tap="lights">
      <path d={string.wire} stroke="#3b4a36" stroke-width="1" fill="none" />
      {#key keyOf("lights")}
        {#each string.bulbs as bulb, i (i)}
          <g
            class="bulb"
            class:chase={acts("lights")}
            style="animation-delay:{acts('lights') ? (i * 0.07).toFixed(2) : `-${((i * 0.37) % 2.4).toFixed(2)}`}s"
          >
            <circle cx={bulb.x} cy={bulb.y} r="6" fill={bulb.colour} opacity=".25" />
            <path d="M {bulb.x} {bulb.y - 3.6} v 1.2" stroke="#3b4a36" stroke-width="2.4" stroke-linecap="round" />
            <ellipse cx={bulb.x} cy={bulb.y} rx="2" ry="2.8" fill={bulb.colour} />
          </g>
        {/each}
      {/key}
    </g>
    {#key keyOf("bauble")}
      <g style={ride(TWIG_X)} data-tap="bauble">
        <g transform="translate({end.x} {end.y})">
          <g class="swing" class:swung={acts("bauble")}>
            <OwlShapes shapes={BAUBLE} /><circle cy="20" r="10" fill="transparent" />
          </g>
        </g>
      </g>
    {/key}
  {/if}

  {#if day.marked === "easter"}
    {#key keyOf("eggs")}
      {#each EGGS as [x, colour, pattern, thread], i (x)}
        <g style={ride(x)} data-tap="eggs">
          <g transform="translate({x} {underOf(x) - 1})">
            <g class="swing" class:swung={acts("eggs")} style="animation-delay:-{i * 0.7}s">
              <OwlShapes shapes={egg(colour, pattern, thread)} /><circle cy={thread + 6} r="9" fill="transparent" />
            </g>
          </g>
        </g>
      {/each}
    {/key}
  {/if}

  {#if day.marked === "nikolaus"}
    {#key keyOf("boot")}
      <g style={ride(BOOT_X)} data-tap="boot">
        <g transform="translate({BOOT_X} {topOf(BOOT_X) + 0.8 - lift})">
          <g class:wobble-boot={acts("boot")}><OwlShapes shapes={BOOT} /><circle cx="3" cy="-16" r="18" fill="transparent" /></g>
        </g>
      </g>
    {/key}
  {/if}

  {#if day.marked === "halloween"}
    {#key keyOf("pumpkin")}
      <g style={ride(PUMPKIN_X)} data-tap="pumpkin">
        <g transform="translate({PUMPKIN_X} {topOf(PUMPKIN_X) + 1})">
          <g class:flare={acts("pumpkin")}>
            {#if night}<circle class="pumpkin-glow" cy="-12" r="30" fill="url(#{uid}-glow)" />{/if}
            <OwlShapes shapes={PUMPKIN} />
            <path d={PUMPKIN_FACE} fill={night ? "#ffd25a" : "#7a3a10"} />
          </g>
        </g>
      </g>
    {/key}
  {/if}

  <!-- Visitors that perch -->
  {#if visitor === "squirrel"}
    {#key keyOf("squirrel")}
      <g style={ride(SQUIRREL_X)} data-tap="squirrel">
        <g transform="translate({SQUIRREL_X} {topOf(SQUIRREL_X) + 1 - lift})">
          <g class:flee={acts("squirrel")}>
            <g class="tail">
              <OwlShapes shapes={SQUIRREL[0].shapes} />
              {#if day.snowLies}<path d={TAIL_SNOW} fill="var(--owl-snow)" stroke="var(--owl-snow-edge)" stroke-width=".6" />{/if}
            </g>
            <OwlShapes shapes={SQUIRREL[1].shapes} />
            <g class="nibble">
              <OwlShapes shapes={SQUIRREL[2].shapes} />
              {#if day.dayOfYear >= 245}<OwlShapes shapes={SQUIRREL[3].shapes} />{/if}
            </g>
            <OwlShapes shapes={SQUIRREL[4].shapes} />
            <rect x="-30" y="-58" width="54" height="60" fill="transparent" />
          </g>
        </g>
      </g>
    {/key}
  {/if}

  {#if visitor === "robin" || visitor === "bluetit"}
    {#key keyOf(visitor)}
      <g style={ride(BIRD_X)} data-tap={visitor}>
        <g transform="translate({BIRD_X} {topOf(BIRD_X) + 0.5 - lift})">
          <g class:flutter={acts(visitor)}>
            <g class="hop">
              <OwlShapes shapes={(visitor === "robin" ? ROBIN : BLUE_TIT)[0].shapes} />
              <rect x="-18" y="-30" width="38" height="32" fill="transparent" />
            </g>
          </g>
        </g>
      </g>
    {/key}
  {/if}

  {#if visitor === "snail"}
    <g style={ride(snailAt)}>
      <path
        d="M {snailAt - 40} {(topOf(snailAt - 40) + 0.8).toFixed(1)} Q {snailAt - 24} {(topOf(snailAt - 24) + 0.5).toFixed(1)} {snailAt - 12} {(topOf(snailAt) + 0.4).toFixed(1)}"
        stroke="var(--owl-trail)"
        stroke-width="1.4"
        fill="none"
        stroke-linecap="round"
      />
      {#key keyOf("snail")}
        <g
          data-tap="snail"
          transform="translate({snailAt.toFixed(1)} {(topOf(snailAt) + 0.6).toFixed(1)}) rotate({((Math.atan2(topOf(snailAt + 6) - topOf(snailAt - 6), 12) * 180) / Math.PI).toFixed(1)})"
        >
          <g class="crawl">
            <g class:hide={acts("snail")}><OwlShapes shapes={SNAIL[0].shapes} /></g>
            <g class:sink={acts("snail")}><OwlShapes shapes={SNAIL[1].shapes} /></g>
            <rect x="-16" y="-20" width="36" height="22" fill="transparent" />
          </g>
        </g>
      {/key}
    </g>
  {/if}

  {#if visitor === "ladybird"}
    {#key keyOf("ladybird")}
      <g style={ride(ladybird.x)} data-tap="ladybird">
        <g transform="translate({ladybird.x.toFixed(1)} {ladybird.y.toFixed(1)}) rotate({ladybird.angle})">
          <g class:fly={acts("ladybird")}>
            <g class="walk"><OwlShapes shapes={LADYBIRD[0].shapes} /></g>
            <circle r="12" fill="transparent" />
          </g>
        </g>
      </g>
    {/key}
  {/if}
</g>

<style>
  .owl-branch-life [data-tap] {
    cursor: pointer;
  }
  .glint {
    animation: glint 3s ease-in-out infinite;
  }
  @keyframes glint {
    50% { opacity: 0.3; }
  }
  .bulb {
    animation: bulb 2.4s ease-in-out infinite;
  }
  @keyframes bulb {
    50% { opacity: 0.5; }
  }
  .bulb.chase {
    animation: chase 0.5s ease-in-out 1;
  }
  @keyframes chase {
    50% { opacity: 0; }
  }
  .swing {
    transform-box: fill-box;
    transform-origin: 50% 0;
    animation: swing 3.6s ease-in-out infinite alternate;
  }
  @keyframes swing {
    from { transform: rotate(-4deg); }
    to { transform: rotate(4deg); }
  }
  .swung {
    animation: swung 1.8s ease-out 1;
  }
  @keyframes swung {
    10% { transform: rotate(18deg); }
    30% { transform: rotate(-12deg); }
    50% { transform: rotate(7deg); }
    70% { transform: rotate(-3deg); }
    100% { transform: rotate(0); }
  }
  .wobble-boot {
    transform-box: fill-box;
    transform-origin: 50% 100%;
    animation: swung 1.4s ease-out 1;
  }
  .flare {
    animation: flare 1s ease-in-out 1;
  }
  @keyframes flare {
    40% { transform: translateY(-6px) scale(1.06); }
  }
  .pumpkin-glow {
    animation: glow 4.5s ease-in-out infinite;
  }
  @keyframes glow {
    50% { opacity: 0.5; }
  }
  .tail {
    transform-box: fill-box;
    transform-origin: 80% 95%;
    animation: tail 3.4s ease-in-out infinite;
  }
  @keyframes tail {
    0%, 70%, 100% { transform: rotate(0); }
    76% { transform: rotate(-9deg); }
    82% { transform: rotate(5deg); }
    88% { transform: rotate(-5deg); }
  }
  .nibble {
    animation: nibble 2.8s ease-in-out infinite;
  }
  @keyframes nibble {
    0%, 60%, 100% { transform: translateY(0); }
    66%, 78% { transform: translateY(-1.5px); }
    72%, 84% { transform: translateY(0); }
  }
  .flee {
    animation: flee 3.8s ease-in-out 1;
  }
  @keyframes flee {
    /* Out of sight before it stops: on a wide panel it is still on the branch there. */
    7% { opacity: 1; }
    10%, 58% { transform: translateX(-110px); opacity: 0; }
    63% { opacity: 1; }
    68%, 89% { transform: translateX(-40px); }
    100% { transform: translateX(0); }
  }
  .hop {
    animation: hop 4.6s ease-in-out infinite;
  }
  @keyframes hop {
    0%, 55%, 100% { transform: translate(0, 0); }
    60% { transform: translate(-5px, -9px); }
    65% { transform: translate(-10px, 0); }
    80% { transform: translate(-10px, 0); }
    85% { transform: translate(-5px, -9px); }
    90% { transform: translate(0, 0); }
  }
  .flutter {
    animation: flutter 1.2s ease-in-out 1;
  }
  @keyframes flutter {
    50% { transform: translate(-6px, -28px); }
  }
  .crawl {
    animation: crawl 40s linear infinite alternate;
  }
  @keyframes crawl {
    to { transform: translateX(12px); }
  }
  .hide {
    animation: hide 3s ease-in-out 1;
  }
  @keyframes hide {
    10%, 90% { opacity: 0; transform: translateX(-6px); }
  }
  .sink {
    animation: sink 3s ease-in-out 1;
  }
  @keyframes sink {
    10%, 90% { transform: translateY(2.4px); }
  }
  .walk {
    animation: walk 6s ease-in-out infinite alternate;
  }
  @keyframes walk {
    from { transform: translateX(-2px); }
    to { transform: translateX(2px); }
  }
  .fly {
    animation: fly 2s ease-in-out 1;
  }
  @keyframes fly {
    50% { transform: translate(30px, -14px); }
  }
  .still :global(*),
  .still {
    animation: none !important;
  }
</style>
