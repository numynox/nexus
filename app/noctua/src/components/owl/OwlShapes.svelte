<!-- The shapes of one of the owl's visitors or trimmings (lib/owlArt.ts), as SVG paths. -->
<script lang="ts">
  import { paint, type Shape } from "../../lib/owlArt";

  let { shapes }: { shapes: Shape[] } = $props();
</script>

{#each shapes as shape, i (i)}
  <path
    d={shape.d}
    fill={paint(shape.fill)}
    stroke={paint(shape.stroke)}
    stroke-width={shape.width}
    stroke-linecap="round"
    stroke-linejoin="round"
    opacity={shape.opacity}
  />
{/each}
