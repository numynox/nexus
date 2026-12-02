-- Abeona: the share link's status page draws the trip on a map
-- (decisions/2026-12-02-abeona-map-on-the-travel-day.md). abeona_shared_trip()
-- adds each stop's coordinates, the stops a ride passes and its line: the
-- route the link already names, now as a line. Nothing about the household,
-- the travellers or the ticket is added. The keys are new; abeona-public
-- passes them through, and older readers ignore them.

create or replace function public.abeona_shared_trip(p_token text)
returns jsonb
language sql
stable
security invoker
set search_path = public
as $$
  select jsonb_build_object(
    'kind', s.kind,
    'expires_at', s.expires_at,
    'trip', jsonb_build_object(
      'uid', md5(t.id::text),
      'origin', t.origin_name,
      'destination', t.destination_name,
      'planned_departure', t.planned_departure,
      'planned_arrival', t.planned_arrival,
      'cancelled', t.status = 'cancelled',
      'final', t.finalized_at is not null,
      'refreshed_at', t.refreshed_at
    ),
    'legs', coalesce((
      select jsonb_agg(jsonb_build_object(
        'uid', md5(t.id::text || ':' || l.idx),
        'mode', l.mode,
        'product', l.product,
        'line_name', l.line_name,
        'headsign', l.headsign,
        'from', jsonb_build_object(
          'name', l.from_name, 'planned', l.planned_departure, 'current', l.departure,
          'planned_platform', l.planned_departure_platform, 'platform', l.departure_platform,
          'lat', l.from_lat, 'lon', l.from_lon),
        'to', jsonb_build_object(
          'name', l.to_name, 'planned', l.planned_arrival, 'current', l.arrival,
          'planned_platform', l.planned_arrival_platform, 'platform', l.arrival_platform,
          'lat', l.to_lat, 'lon', l.to_lon),
        -- The stops it passes, as the map needs them: name, place, times; nothing else of the saved stopover.
        'stopovers', coalesce((
          select jsonb_agg(jsonb_build_object(
            'name', so->>'name', 'lat', so->'lat', 'lon', so->'lon',
            'planned_arrival', so->'planned_arrival', 'arrival', so->'arrival',
            'planned_departure', so->'planned_departure', 'departure', so->'departure',
            'cancelled', coalesce((so->>'cancelled')::boolean, false)
          ) order by n)
          from jsonb_array_elements(l.stopovers) with ordinality as e(so, n)
        ), '[]'::jsonb),
        'polyline', l.polyline,
        'cancelled', l.cancelled,
        'realtime', l.realtime,
        'final', l.final
      ) order by l.idx)
      from public.abeona_legs l where l.trip_id = t.id
    ), '[]'::jsonb),
    'refresh', jsonb_build_object(
      'refresh_token', t.refresh_token,
      'source', t.source,
      'legs', coalesce((
        select jsonb_agg(jsonb_build_object(
          'trip_ref', l.trip_ref, 'from_id', l.from_id, 'to_id', l.to_id,
          'from_name', l.from_name, 'to_name', l.to_name
        ) order by l.idx)
        from public.abeona_legs l where l.trip_id = t.id
      ), '[]'::jsonb)
    )
  )
  from public.abeona_share_links s
  join public.abeona_trips t on t.id = s.trip_id
  where s.token = p_token
    and p_token ~ '^[0-9a-f]{36}$'
    and s.expires_at > now();
$$;

revoke all on function public.abeona_shared_trip(text) from public, anon, authenticated;
grant execute on function public.abeona_shared_trip(text) to service_role;
