/**
 * The tiny spider of the web. It lives under the bark at the web's upper left
 * corner, comes out to sit in the middle for a few seconds every so often,
 * and hurries there when the web is tapped: something may be caught. It looks
 * left and right, finds nothing, and goes home. The Android app's OwlSpider.kt holds
 * the same.
 */

import type { Shape } from "./owlArt.ts";

/** Where the spider is: [out] from 0 (hidden) to 1 (the web's middle), heading [angle] degrees. */
export interface SpiderPose {
  out: number;
  angle: number;
}

/** Hidden, heading along its thread for the middle. */
export const SPIDER_HOME: SpiderPose = { out: 0, angle: 30 };

/** How long its answer to a tap takes, in seconds. */
const HUNT = 6.6;

/** A value through keyframes ([at, value]), straight between them. */
export function keyframes(t: number, points: [number, number][]): number {
  if (t <= points[0][0]) return points[0][1];
  for (let i = 1; i < points.length; i++) {
    const [a, va] = points[i - 1];
    const [b, vb] = points[i];
    if (t <= b) return va + ((vb - va) * (t - a)) / (b - a);
  }
  return points[points.length - 1][1];
}

function patrol(time: number): SpiderPose {
  const t = time % 40;
  return {
    out: keyframes(t, [[0, 0], [8, 0], [11, 1], [17, 1], [20.5, 0], [40, 0]]),
    angle: keyframes(t, [[0, 30], [10.6, 30], [11.4, 90], [16.2, 90], [17, 210], [20.5, 210], [20.6, 30], [40, 30]]),
  };
}

/** The spider at [time], [since] seconds after the last tap on its web, which found it at [from]; or never tapped. */
export function spiderAt(time: number, since: number | null = null, from: SpiderPose = SPIDER_HOME): SpiderPose {
  if (since === null) return patrol(time);
  if (since >= HUNT) return patrol(since - HUNT);
  return {
    out: keyframes(since, [[0.3, from.out], [0.9, 1], [4.6, 1], [HUNT, 0]]),
    angle: keyframes(since, [[0, from.angle], [0.3, 30], [1.2, 30], [1.5, -5], [2.1, -5], [2.5, 65], [3.1, 65], [3.5, 30], [4, 30], [4.6, 210], [6.6, 210]]),
  };
}

/** How far its legs are swung, in degrees: they step as it moves and rest when it does. */
export const stride = (out: number) => 9 * Math.sin(out * 44);

/** Its legs, in two sets that swing against each other, and its body; head towards +x. */
export const SPIDER_LEGS: Shape[] = [
  { d: "M 1.8 1.1 Q 4 3.4 6.6 2.4 M 0.4 1.4 Q -0.6 4.4 -2.2 5.8 M 1.2 -1.4 Q 2.4 -4.6 4.4 -5.4 M -0.2 -1.2 Q -3 -4 -6.2 -4.4", stroke: "#a5683a", width: 0.7 },
  { d: "M 1.2 1.4 Q 2.4 4.6 4.4 5.4 M -0.2 1.2 Q -3 4 -6.2 4.4 M 1.8 -1.1 Q 4 -3.4 6.6 -2.4 M 0.4 -1.4 Q -0.6 -4.4 -2.2 -5.8", stroke: "#a5683a", width: 0.7 },
];
export const SPIDER_BODY: Shape[] = [
  { d: "M -5.9 0 A 3.3 2.7 0 1 0 0.7 0 A 3.3 2.7 0 1 0 -5.9 0 Z", fill: "#b06a35" },
  { d: "M -4.6 0 L -0.8 0 M -2.7 -1.3 L -2.7 1.3", stroke: "#f3e4d0", width: 0.7 },
  { d: "M -0.5 0 A 2 1.8 0 1 0 3.5 0 A 2 1.8 0 1 0 -0.5 0 Z", fill: "#8a5128" },
  { d: "M 1.7 -0.85 A 0.8 0.8 0 1 0 3.3 -0.85 A 0.8 0.8 0 1 0 1.7 -0.85 Z M 1.7 0.85 A 0.8 0.8 0 1 0 3.3 0.85 A 0.8 0.8 0 1 0 1.7 0.85 Z", fill: "#ffffff" },
  { d: "M 2.4 -0.8 A 0.4 0.4 0 1 0 3.2 -0.8 A 0.4 0.4 0 1 0 2.4 -0.8 Z M 2.4 0.8 A 0.4 0.4 0 1 0 3.2 0.8 A 0.4 0.4 0 1 0 2.4 0.8 Z", fill: "#141414" },
];
