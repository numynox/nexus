// Decoding and thinning the route geometry.
//
// Transitous returns Google-encoded polylines (precision 6 for rail), often
// tens of thousands of points for one ICE run. The clients only draw a line
// on a map and the database only measures it, so it is thinned here.

export function decodePolyline(encoded: string, precision = 6): [number, number][] {
  const factor = Math.pow(10, precision);
  const points: [number, number][] = [];
  let index = 0;
  let lat = 0;
  let lon = 0;

  while (index < encoded.length) {
    for (const axis of [0, 1]) {
      let result = 0;
      let shift = 0;
      let byte: number;
      do {
        byte = encoded.charCodeAt(index++) - 63;
        result |= (byte & 0x1f) << shift;
        shift += 5;
      } while (byte >= 0x20 && index < encoded.length);
      const delta = result & 1 ? ~(result >> 1) : result >> 1;
      if (axis === 0) lat += delta;
      else lon += delta;
    }
    points.push([lon / factor, lat / factor]);
  }
  return points;
}

function perpendicularDistance(
  p: [number, number],
  a: [number, number],
  b: [number, number],
): number {
  const dx = b[0] - a[0];
  const dy = b[1] - a[1];
  if (dx === 0 && dy === 0) return Math.hypot(p[0] - a[0], p[1] - a[1]);
  const t = ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / (dx * dx + dy * dy);
  const clamped = Math.max(0, Math.min(1, t));
  return Math.hypot(p[0] - (a[0] + clamped * dx), p[1] - (a[1] + clamped * dy));
}

/** Douglas–Peucker, iterative so a long line cannot overflow the stack. */
export function simplify(points: [number, number][], tolerance = 0.0004): [number, number][] {
  if (points.length <= 2) return points;
  const keep = new Uint8Array(points.length);
  keep[0] = 1;
  keep[points.length - 1] = 1;
  const stack: [number, number][] = [[0, points.length - 1]];

  while (stack.length > 0) {
    const [start, end] = stack.pop()!;
    let maxDistance = 0;
    let index = -1;
    for (let i = start + 1; i < end; i++) {
      const d = perpendicularDistance(points[i], points[start], points[end]);
      if (d > maxDistance) {
        maxDistance = d;
        index = i;
      }
    }
    if (index !== -1 && maxDistance > tolerance) {
      keep[index] = 1;
      stack.push([start, index], [index, end]);
    }
  }

  const round = (v: number) => Math.round(v * 1e5) / 1e5;
  return points.filter((_, i) => keep[i]).map(([x, y]) => [round(x), round(y)]);
}

function nearest(points: [number, number][], p: [number, number], from = 0): number {
  let best = from;
  let bestDistance = Infinity;
  for (let i = from; i < points.length; i++) {
    const d = Math.hypot(points[i][0] - p[0], points[i][1] - p[1]);
    if (d < bestDistance) {
      bestDistance = d;
      best = i;
    }
  }
  return best;
}

/**
 * The part of [points] between the points nearest [a] and [b], in that
 * order, with a and b themselves as its ends. Null when b comes before a on
 * the line (a loop the nearest points cannot tell apart).
 */
export function cutBetween(points: [number, number][], a: [number, number], b: [number, number]): [number, number][] | null {
  if (points.length < 2) return null;
  const i = nearest(points, a);
  const j = nearest(points, b, i);
  if (j <= i) return null;
  return [a, ...points.slice(i + 1, j), b];
}
