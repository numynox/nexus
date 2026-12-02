// Transitous (https://transitous.org), a community-run MOTIS instance over
// open GTFS and GTFS-RT feeds for most of Europe. Free for non-commercial use
// with attribution, best effort, no key. For Germany it carries DB's realtime
// (delays, platforms, cancellations) for the current day.
//
// bahn.de's own API refuses requests from data-centre addresses
// ("OPS_BLOCKED"), so it cannot be the server-side source
// (decisions/2026-11-02-abeona-transit-providers.md).

import type { Journey, Leg, LegMode, Station, Stopover, StopTime } from "./contract.ts";
import { cacheKey, type TransitCache, TTL_SECONDS } from "./cache.ts";
import { decodePolyline, simplify } from "./polyline.ts";
import { type Approach, approachOf, type ApproachRun, approachRunOf } from "./approach.ts";

const BASE = "https://api.transitous.org";
const USER_AGENT = "Nexus-Abeona/1.0 (https://github.com/numynox/nexus)";
const TIMEOUT_MS = 10000;

const RAIL_MODES = new Set([
  "RAIL",
  "HIGHSPEED_RAIL",
  "LONG_DISTANCE",
  "NIGHT_RAIL",
  "REGIONAL_FAST_RAIL",
  "REGIONAL_RAIL",
  "SUBURBAN",
]);
const BUS_MODES = new Set(["BUS", "COACH"]);

// deno-lint-ignore no-explicit-any
type Json = any;

export class ProviderError extends Error {
  constructor(message: string, readonly status = 502) {
    super(message);
  }
}

let cache: TransitCache | null = null;

/** Lets the function's entry point hand in the response cache (cache.ts); null turns it off. */
export function useCache(next: TransitCache | null) {
  cache = next;
}

/** A Transitous GET, answered from the cache while it is fresh. */
async function get(path: string, params: Record<string, string | undefined>): Promise<Json> {
  const ttl = TTL_SECONDS[path];
  const key = cache && ttl ? await cacheKey(path, params) : null;
  if (cache && key) {
    const hit = await cache.get(key, ttl);
    if (hit !== undefined) return hit;
  }
  const payload = await fetchJson(path, params);
  if (cache && key) await cache.put(key, payload);
  return payload;
}

async function fetchJson(path: string, params: Record<string, string | undefined>): Promise<Json> {
  const url = new URL(path, BASE);
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined) url.searchParams.set(key, value);
  }
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const response = await fetch(url, {
      headers: { "User-Agent": USER_AGENT, Accept: "application/json" },
      signal: controller.signal,
    });
    if (response.status === 404) throw new ProviderError("Not found", 404);
    if (response.status === 429) throw new ProviderError("Transitous is rate limiting, try again shortly", 429);
    if (response.status === 400) {
      const body = await response.json().catch(() => null);
      const message = typeof body?.error === "string" ? body.error : "";
      if (message.includes("outside of loaded timetable window")) {
        throw new ProviderError(
          "Transitous only has timetables from about a month ago onwards. Older trips can be imported from a CSV file.",
          400,
        );
      }
      throw new ProviderError(`Transitous refused the request${message ? `: ${message}` : ""}`, 400);
    }
    if (!response.ok) throw new ProviderError(`Transitous answered HTTP ${response.status}`);
    return await response.json();
  } catch (error) {
    if (error instanceof ProviderError) throw error;
    if (error instanceof Error && error.name === "AbortError") {
      throw new ProviderError("Transitous did not respond in time", 504);
    }
    throw new ProviderError(`Could not reach Transitous: ${error instanceof Error ? error.message : error}`);
  } finally {
    clearTimeout(timeout);
  }
}

function str(value: unknown): string | null {
  return typeof value === "string" && value.trim() !== "" ? value.trim() : null;
}

function num(value: unknown): number | null {
  return typeof value === "number" && Number.isFinite(value) ? value : null;
}

function legMode(mode: string): LegMode {
  if (mode === "WALK") return "walk";
  if (RAIL_MODES.has(mode)) return "train";
  if (BUS_MODES.has(mode)) return "bus";
  return "other";
}

/** "ICE 932" → "ICE", "S 8" → "S", "RE4" → "RE". */
export function productOf(displayName: string | null): string | null {
  if (!displayName) return null;
  const match = /^([A-Za-zÄÖÜäöü]{1,5})(?=\s|\d|$)/.exec(displayName.trim());
  if (!match) return null;
  const product = match[1].toUpperCase();
  return product === "BUS" ? "Bus" : product;
}

function hasRealtime(reason: unknown): boolean {
  return typeof reason === "string" && reason !== "NO_RT_DATA" && reason !== "SCHEDULED";
}

// IANA zones of the countries Transitous covers around Abeona's, to their
// ISO codes. A stop carries its zone (`tz`); that is the most reliable
// country hint the plan answer has.
const ZONE_COUNTRY: Record<string, string> = {
  "Europe/Berlin": "DE", "Europe/Busingen": "DE", "Europe/Vienna": "AT", "Europe/Zurich": "CH",
  "Europe/Vaduz": "LI", "Europe/Rome": "IT", "Europe/San_Marino": "SM", "Europe/Vatican": "VA",
  "Europe/Copenhagen": "DK", "Europe/Paris": "FR", "Europe/Monaco": "MC", "Europe/Amsterdam": "NL",
  "Europe/Brussels": "BE", "Europe/Luxembourg": "LU", "Europe/Prague": "CZ", "Europe/Warsaw": "PL",
  "Europe/Budapest": "HU", "Europe/Bratislava": "SK", "Europe/Ljubljana": "SI", "Europe/Zagreb": "HR",
  "Europe/Madrid": "ES", "Europe/Lisbon": "PT", "Europe/London": "GB", "Europe/Dublin": "IE",
  "Europe/Oslo": "NO", "Europe/Stockholm": "SE", "Europe/Helsinki": "FI", "Europe/Belgrade": "RS",
  "Europe/Bucharest": "RO", "Europe/Sofia": "BG", "Europe/Athens": "GR", "Europe/Tallinn": "EE",
  "Europe/Riga": "LV", "Europe/Vilnius": "LT",
};

/**
 * A stop's ISO country: from its time zone, else from the code inside its id
 * (DELFI's "de:09162:100", "at:45:50002", "ch:1:sloid:10"), else null.
 * Approximate at borders only where a feed names a foreign zone.
 */
export function countryOf(place: Json): string | null {
  const zone = str(place?.tz);
  if (zone && ZONE_COUNTRY[zone]) return ZONE_COUNTRY[zone];
  const id = str(place?.parentId) ?? str(place?.stopId) ?? "";
  const match = /([a-z]{2}):[0-9]+/.exec(id);
  return match ? match[1].toUpperCase() : null;
}

function stopTime(place: Json, kind: "departure" | "arrival"): StopTime {
  const planned = kind === "departure"
    ? str(place?.scheduledDeparture) ?? str(place?.departure)
    : str(place?.scheduledArrival) ?? str(place?.arrival);
  const reason = kind === "departure" ? place?.departureTimestampReason : place?.arrivalTimestampReason;
  return {
    id: str(place?.parentId) ?? str(place?.stopId),
    name: str(place?.name) ?? "Unknown stop",
    lat: num(place?.lat),
    lon: num(place?.lon),
    planned,
    current: hasRealtime(reason) ? str(place?.[kind]) : null,
    planned_platform: str(place?.scheduledTrack),
    platform: str(place?.track) ?? str(place?.scheduledTrack),
    cancelled: place?.cancelled === true,
    country: countryOf(place),
  };
}

function stopover(place: Json): Stopover {
  return {
    id: str(place?.parentId) ?? str(place?.stopId),
    name: str(place?.name) ?? "Unknown stop",
    lat: num(place?.lat),
    lon: num(place?.lon),
    planned_arrival: str(place?.scheduledArrival),
    arrival: hasRealtime(place?.arrivalTimestampReason) ? str(place?.arrival) : null,
    planned_departure: str(place?.scheduledDeparture),
    departure: hasRealtime(place?.departureTimestampReason) ? str(place?.departure) : null,
    cancelled: place?.cancelled === true,
  };
}

// ── Stops named without their town ─────────────────────────────────────────
// Some feeds name a stop by itself: DELFI calls Stuttgart's main station
// "Hauptbahnhof" and München-Pasing "Pasing" in a train's list of stops, so a
// traveller sees "✓ Hauptbahnhof 21:52" and cannot tell which. The town comes
// from Transitous's reverse geocoder (the stop's administrative areas), once
// per stop and cached for a month. Only the stops a ride passes are renamed:
// a ride's own start and end are matched by name elsewhere.

const STATION_WORD = /^(haupt)?(bahnhof|bf\.?|hbf\.?)(\s+(süd|nord|ost|west|mitte|tief|oben))?$|^(süd|nord|ost|west|mitte|zob|busbahnhof)$/i;

/** A name that may lack its town: one word ("Pasing"), or a station word alone ("Hauptbahnhof"). Never one with a comma. */
export function mayLackTown(name: string): boolean {
  const bare = name.replace(/\([^)]*\)/g, " ").replace(/\s+/g, " ").trim();
  if (bare === "" || bare.includes(",")) return false;
  return !bare.includes(" ") || STATION_WORD.test(bare);
}

/**
 * The town of a reverse-geocoder match's areas: the municipality (level 8),
 * else a city that is its own district (level 6, "München", "Stuttgart"),
 * never a district, county or region.
 */
export function townOf(areas: unknown): string | null {
  if (!Array.isArray(areas)) return null;
  const at = (level: number) => areas.find((a) => num(a?.adminLevel) === level && str(a?.name));
  const municipality = at(8);
  if (municipality) return str(municipality.name);
  const city = at(6);
  const name = city ? str(city.name) : null;
  return name && !/^(landkreis|kreis|region|regierungsbezirk|bezirk|provin|arrondissement)/i.test(name) ? name : null;
}

/** "Hauptbahnhof" in Stuttgart → "Stuttgart, Hauptbahnhof"; a name that already says its town stays. */
export function withTown(name: string, town: string | null): string {
  if (!town) return name;
  const key = town.split(/[\s(,/-]/)[0].toLowerCase();
  return key.length < 3 || name.toLowerCase().includes(key) ? name : `${town}, ${name}`;
}

/** Renames the passed stops of [legs] that lack their town, in place. A failed lookup keeps the name. */
async function nameTowns(legs: Leg[]): Promise<void> {
  const byPlace = new Map<string, Stopover[]>();
  for (const leg of legs) {
    for (const stop of leg.stopovers) {
      if (stop.lat === null || stop.lon === null || !mayLackTown(stop.name)) continue;
      const place = `${stop.lat.toFixed(4)},${stop.lon.toFixed(4)}`;
      byPlace.set(place, [...(byPlace.get(place) ?? []), stop]);
    }
  }
  const places = [...byPlace.keys()];
  for (let i = 0; i < places.length; i += 6) {
    await Promise.all(places.slice(i, i + 6).map(async (place) => {
      try {
        const matches: Json[] = await get("/api/v1/reverse-geocode", { place, type: "STOP" });
        const town = Array.isArray(matches) && matches.length > 0 ? townOf(matches[0]?.areas) : null;
        for (const stop of byPlace.get(place) ?? []) stop.name = withTown(stop.name, town);
      } catch {
        // The bare name is still a name.
      }
    }));
  }
}

function polylineOf(leg: Json): [number, number][] | null {
  const geometry = leg?.legGeometry;
  if (!geometry || typeof geometry.points !== "string" || geometry.points === "") return null;
  const points = decodePolyline(geometry.points, typeof geometry.precision === "number" ? geometry.precision : 6);
  return points.length >= 2 ? simplify(points) : null;
}

function normaliseLeg(leg: Json): Leg {
  const mode = legMode(String(leg?.mode ?? ""));
  const lineName = mode === "walk" ? null : str(leg?.displayName) ?? str(leg?.tripShortName) ?? str(leg?.routeShortName);
  return {
    mode,
    product: mode === "walk" ? null : productOf(lineName),
    line_name: lineName,
    trip_ref: mode === "walk" ? null : str(leg?.tripId),
    headsign: str(leg?.headsign),
    operator: str(leg?.agencyName),
    from: stopTime(leg?.from, "departure"),
    to: stopTime(leg?.to, "arrival"),
    stopovers: Array.isArray(leg?.intermediateStops) ? leg.intermediateStops.map(stopover) : [],
    polyline: mode === "walk" ? null : polylineOf(leg),
    cancelled: leg?.cancelled === true,
    realtime: leg?.realTime === true,
  };
}

function normaliseItinerary(itinerary: Json): Journey {
  const legs: Leg[] = (Array.isArray(itinerary?.legs) ? itinerary.legs : []).map(normaliseLeg);
  // A walk to or from the very first or last stop is noise for a train trip.
  while (legs.length > 1 && legs[0].mode === "walk") legs.shift();
  while (legs.length > 1 && legs[legs.length - 1].mode === "walk") legs.pop();
  return {
    provider: "transitous",
    refresh_token: str(itinerary?.id),
    legs,
  };
}

export async function locations(query: string): Promise<Station[]> {
  const results: Json[] = await get("/api/v1/geocode", { text: query, type: "STOP" });
  const seen = new Set<string>();
  const stations: Station[] = [];
  for (const r of Array.isArray(results) ? results : []) {
    const modes: string[] = Array.isArray(r?.modes) ? r.modes : [];
    if (!modes.some((m) => RAIL_MODES.has(m))) continue;
    const name = str(r?.name);
    const id = str(r?.id);
    if (!name || !id) continue;
    const key = `${name}|${Math.round((r.lat ?? 0) * 100)}|${Math.round((r.lon ?? 0) * 100)}`;
    if (seen.has(key)) continue;
    seen.add(key);
    stations.push({ id, name, lat: r.lat, lon: r.lon, country: str(r?.country) });
    if (stations.length >= 8) break;
  }
  return stations;
}

export async function journeys(input: {
  from: string;
  to: string;
  time: string;
  arriveBy: boolean;
  products: "all" | "regional";
  cursor?: string;
  /** How many itineraries to ask for; 6 by default. */
  count?: number;
}): Promise<{ journeys: Journey[]; next_cursor: string | null; previous_cursor: string | null }> {
  const modes = input.products === "regional" ? "REGIONAL_RAIL,REGIONAL_FAST_RAIL,SUBURBAN" : "RAIL";
  const payload = await get("/api/v6/plan", {
    fromPlace: input.from,
    toPlace: input.to,
    time: input.time,
    arriveBy: String(input.arriveBy),
    transitModes: modes,
    numItineraries: String(input.count ?? 6),
    detailedTransfers: "false",
    pageCursor: input.cursor,
  });
  const itineraries: Json[] = Array.isArray(payload?.itineraries) ? payload.itineraries : [];
  // No towns looked up here: a search has to be quick, and a saved trip gets them on its first refresh.
  return {
    journeys: itineraries.map(normaliseItinerary).filter((j) => j.legs.some((l) => l.mode !== "walk")),
    next_cursor: str(payload?.nextPageCursor),
    previous_cursor: str(payload?.previousPageCursor),
  };
}

/** The whole journey again, live. Experimental upstream, so it may fail. */
export async function refreshItinerary(token: string): Promise<Journey> {
  const payload = await get("/api/v6/refresh-itinerary", {
    itineraryId: token,
    detailedTransfers: "false",
    detailedLegs: "false",
  });
  const journey = normaliseItinerary(payload);
  await nameTowns(journey.legs);
  return journey;
}

function sameStop(place: Json, id: string | null, name: string): boolean {
  if (id && (place?.stopId === id || place?.parentId === id)) return true;
  return str(place?.name)?.toLowerCase() === name.toLowerCase();
}

/**
 * One leg again, live: fetch its whole trip and cut out the part between the
 * saved boarding and alighting stops.
 */
export async function refreshLeg(saved: {
  trip_ref: string;
  from_id: string | null;
  to_id: string | null;
  from_name: string;
  to_name: string;
}): Promise<Leg | null> {
  const itinerary = await get("/api/v6/trip", { tripId: saved.trip_ref, detailedLegs: "false" });
  const leg = Array.isArray(itinerary?.legs) ? itinerary.legs[0] : null;
  if (!leg) return null;
  const stops: Json[] = [leg.from, ...(Array.isArray(leg.intermediateStops) ? leg.intermediateStops : []), leg.to];
  const start = stops.findIndex((s) => sameStop(s, saved.from_id, saved.from_name));
  if (start === -1) return null;
  const endOffset = stops.slice(start + 1).findIndex((s) => sameStop(s, saved.to_id, saved.to_name));
  if (endOffset === -1) return null;
  const end = start + 1 + endOffset;
  const normalised = normaliseLeg({
    ...leg,
    from: stops[start],
    to: stops[end],
    intermediateStops: stops.slice(start + 1, end),
    legGeometry: null,
  });
  await nameTowns([normalised]);
  return normalised;
}

/**
 * Where the train is on its way to the saved boarding stop (approach.ts),
 * from its whole run as the provider sees it now, and the stretch of its run
 * the map draws it on.
 */
export async function approachLeg(
  saved: { trip_ref: string; from_id: string | null; from_name: string },
  now = Date.now(),
): Promise<{ approach: Approach | null; run: ApproachRun | null }> {
  const itinerary = await get("/api/v6/trip", { tripId: saved.trip_ref, detailedLegs: "true" });
  const leg = Array.isArray(itinerary?.legs) ? itinerary.legs[0] : null;
  if (!leg) return { approach: null, run: null };
  const stops: Json[] = [leg.from, ...(Array.isArray(leg.intermediateStops) ? leg.intermediateStops : []), leg.to];
  const board = stops.findIndex((s) => sameStop(s, saved.from_id, saved.from_name));
  if (board === -1) return { approach: null, run: null };
  const run = stops.map(stopover);
  return { approach: approachOf(run, board, now), run: approachRunOf(run, board, now, polylineOf(leg)) };
}
