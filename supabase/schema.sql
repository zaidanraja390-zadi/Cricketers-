-- =============================================================================
-- Cricketers (PitchPulse) — Supabase PostgreSQL Schema, RLS, Storage & Realtime
-- Non-destructive & safe to re-run on both fresh and existing Supabase projects.
-- Run this script in Supabase Dashboard -> SQL Editor -> New query.
-- =============================================================================

-- 1. Tables & Non-Destructive Additive Columns ------------------------------

create table if not exists public.users (
    id text primary key,
    name text not null default '',
    username text not null default '',
    role text not null default 'PLAYER',
    team_id text,
    player_id text,
    avatar_uri text,
    location text not null default '',
    player_role text not null default 'ALL_ROUNDER',
    batting_style text not null default 'Right-hand bat',
    bowling_style text not null default 'Right-arm medium',
    is_suspended boolean not null default false,
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.users add column if not exists name text not null default '';
alter table public.users add column if not exists username text not null default '';
alter table public.users add column if not exists role text not null default 'PLAYER';
alter table public.users add column if not exists team_id text;
alter table public.users add column if not exists player_id text;
alter table public.users add column if not exists avatar_uri text;
alter table public.users add column if not exists location text not null default '';
alter table public.users add column if not exists player_role text not null default 'ALL_ROUNDER';
alter table public.users add column if not exists batting_style text not null default 'Right-hand bat';
alter table public.users add column if not exists bowling_style text not null default 'Right-arm medium';
alter table public.users add column if not exists is_suspended boolean not null default false;
alter table public.users add column if not exists created_at bigint not null default (extract(epoch from now()) * 1000)::bigint;

create unique index if not exists idx_users_username_lower
    on public.users (lower(username))
    where username <> '';

create table if not exists public.teams (
    id text primary key,
    name text not null default '',
    location text not null default '',
    category text not null default 'T20',
    captain_id text not null default '',
    captain_name text not null default '',
    captain_phone text not null default '',
    description text not null default '',
    logo_color_hex bigint not null default 4279061038,
    logo_initials text not null default 'CC',
    logo_uri text,
    is_verified boolean not null default true,
    is_suspended boolean not null default false,
    wins integer not null default 0,
    losses integer not null default 0,
    draws integer not null default 0,
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.teams add column if not exists name text not null default '';
alter table public.teams add column if not exists location text not null default '';
alter table public.teams add column if not exists category text not null default 'T20';
alter table public.teams add column if not exists captain_id text not null default '';
alter table public.teams add column if not exists captain_name text not null default '';
alter table public.teams add column if not exists captain_phone text not null default '';
alter table public.teams add column if not exists description text not null default '';
alter table public.teams add column if not exists logo_color_hex bigint not null default 4279061038;
alter table public.teams add column if not exists logo_initials text not null default 'CC';
alter table public.teams add column if not exists logo_uri text;
alter table public.teams add column if not exists is_verified boolean not null default true;
alter table public.teams add column if not exists is_suspended boolean not null default false;
alter table public.teams add column if not exists wins integer not null default 0;
alter table public.teams add column if not exists losses integer not null default 0;
alter table public.teams add column if not exists draws integer not null default 0;
alter table public.teams add column if not exists created_at bigint not null default (extract(epoch from now()) * 1000)::bigint;

create unique index if not exists idx_teams_name_lower
    on public.teams (lower(name))
    where name <> '';

create table if not exists public.players (
    id text primary key,
    team_id text not null default '',
    user_id text,
    name text not null default '',
    jersey_number integer not null default 0,
    role text not null default 'BATSMAN',
    batting_style text not null default 'Right-hand bat',
    bowling_style text not null default 'Right-arm medium',
    photo_uri text,
    is_authorized_scorer boolean not null default false,
    matches_played integer not null default 0,
    total_runs integer not null default 0,
    balls_faced integer not null default 0,
    fours integer not null default 0,
    sixes integer not null default 0,
    innings_batted integer not null default 0,
    not_outs integer not null default 0,
    high_score integer not null default 0,
    wickets integer not null default 0,
    overs_bowled_balls integer not null default 0,
    runs_conceded integer not null default 0,
    best_bowling_wickets integer not null default 0,
    best_bowling_runs integer not null default 0
);

alter table public.players add column if not exists team_id text not null default '';
alter table public.players add column if not exists user_id text;
alter table public.players add column if not exists name text not null default '';
alter table public.players add column if not exists jersey_number integer not null default 0;
alter table public.players add column if not exists role text not null default 'BATSMAN';
alter table public.players add column if not exists batting_style text not null default 'Right-hand bat';
alter table public.players add column if not exists bowling_style text not null default 'Right-arm medium';
alter table public.players add column if not exists photo_uri text;
alter table public.players add column if not exists is_authorized_scorer boolean not null default false;
alter table public.players add column if not exists matches_played integer not null default 0;
alter table public.players add column if not exists total_runs integer not null default 0;
alter table public.players add column if not exists balls_faced integer not null default 0;
alter table public.players add column if not exists fours integer not null default 0;
alter table public.players add column if not exists sixes integer not null default 0;
alter table public.players add column if not exists innings_batted integer not null default 0;
alter table public.players add column if not exists not_outs integer not null default 0;
alter table public.players add column if not exists high_score integer not null default 0;
alter table public.players add column if not exists wickets integer not null default 0;
alter table public.players add column if not exists overs_bowled_balls integer not null default 0;
alter table public.players add column if not exists runs_conceded integer not null default 0;
alter table public.players add column if not exists best_bowling_wickets integer not null default 0;
alter table public.players add column if not exists best_bowling_runs integer not null default 0;

create index if not exists idx_players_team_id on public.players (team_id);

create table if not exists public.matches (
    id text primary key,
    home_team_id text not null default '',
    away_team_id text not null default '',
    home_team_name text not null default '',
    away_team_name text not null default '',
    proposer_captain_id text not null default '',
    status text not null default 'PENDING',
    format text not null default 'T20',
    overs_per_side integer not null default 20,
    scheduled_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    venue text not null default '',
    proposal_note text not null default '',
    last_counter_by_team_name text not null default '',
    toss_winner_team_id text,
    toss_winner_name text,
    toss_decision text,
    current_innings integer not null default 1,
    batting_team_id text,
    bowling_team_id text,
    home_runs integer not null default 0,
    home_wickets integer not null default 0,
    home_legal_balls integer not null default 0,
    away_runs integer not null default 0,
    away_wickets integer not null default 0,
    away_legal_balls integer not null default 0,
    striker_player_id text,
    non_striker_player_id text,
    current_bowler_player_id text,
    authorized_scorer_ids_csv text not null default '',
    winner_team_id text,
    result_summary text,
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.matches add column if not exists home_team_id text not null default '';
alter table public.matches add column if not exists away_team_id text not null default '';
alter table public.matches add column if not exists home_team_name text not null default '';
alter table public.matches add column if not exists away_team_name text not null default '';
alter table public.matches add column if not exists proposer_captain_id text not null default '';
alter table public.matches add column if not exists status text not null default 'PENDING';
alter table public.matches add column if not exists format text not null default 'T20';
alter table public.matches add column if not exists overs_per_side integer not null default 20;
alter table public.matches add column if not exists scheduled_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint;
alter table public.matches add column if not exists venue text not null default '';
alter table public.matches add column if not exists proposal_note text not null default '';
alter table public.matches add column if not exists last_counter_by_team_name text not null default '';
alter table public.matches add column if not exists toss_winner_team_id text;
alter table public.matches add column if not exists toss_winner_name text;
alter table public.matches add column if not exists toss_decision text;
alter table public.matches add column if not exists current_innings integer not null default 1;
alter table public.matches add column if not exists batting_team_id text;
alter table public.matches add column if not exists bowling_team_id text;
alter table public.matches add column if not exists home_runs integer not null default 0;
alter table public.matches add column if not exists home_wickets integer not null default 0;
alter table public.matches add column if not exists home_legal_balls integer not null default 0;
alter table public.matches add column if not exists away_runs integer not null default 0;
alter table public.matches add column if not exists away_wickets integer not null default 0;
alter table public.matches add column if not exists away_legal_balls integer not null default 0;
alter table public.matches add column if not exists striker_player_id text;
alter table public.matches add column if not exists non_striker_player_id text;
alter table public.matches add column if not exists current_bowler_player_id text;
alter table public.matches add column if not exists authorized_scorer_ids_csv text not null default '';
alter table public.matches add column if not exists winner_team_id text;
alter table public.matches add column if not exists result_summary text;
alter table public.matches add column if not exists created_at bigint not null default (extract(epoch from now()) * 1000)::bigint;
alter table public.matches add column if not exists updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint;

create table if not exists public.ball_events (
    id text primary key,
    match_id text not null default '',
    innings_number integer not null default 1,
    over_number integer not null default 0,
    ball_in_over integer not null default 0,
    batting_team_id text not null default '',
    bowling_team_id text not null default '',
    striker_id text not null default '',
    striker_name text not null default '',
    non_striker_id text not null default '',
    bowler_id text not null default '',
    bowler_name text not null default '',
    runs_scored integer not null default 0,
    extra_runs integer not null default 0,
    extra_type text not null default 'NONE',
    is_four boolean not null default false,
    is_six boolean not null default false,
    is_wicket boolean not null default false,
    wicket_type text not null default 'NONE',
    dismissed_player_id text,
    dismissed_player_name text,
    commentary text not null default '',
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.ball_events add column if not exists match_id text not null default '';
create index if not exists idx_ball_events_match_id on public.ball_events (match_id);

create table if not exists public.player_match_stats (
    id text primary key,
    match_id text not null default '',
    player_id text not null default '',
    team_id text not null default '',
    player_name text not null default '',
    innings_number integer not null default 1,
    runs integer not null default 0,
    balls_faced integer not null default 0,
    fours integer not null default 0,
    sixes integer not null default 0,
    is_out boolean not null default false,
    dismissal_text text not null default 'not out',
    overs_balls integer not null default 0,
    runs_conceded integer not null default 0,
    wickets integer not null default 0,
    match_date_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    opponent_name text not null default ''
);

alter table public.player_match_stats add column if not exists match_id text not null default '';
create index if not exists idx_player_match_stats_match_id on public.player_match_stats (match_id);

create table if not exists public.chat_messages (
    id text primary key,
    channel_id text not null default '',
    chat_type text not null default 'TEAM',
    sender_id text not null default '',
    sender_name text not null default '',
    sender_role text not null default 'PLAYER',
    team_tag text not null default '',
    text text not null default '',
    image_uri text,
    is_announcement boolean not null default false,
    is_deleted boolean not null default false,
    timestamp bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.chat_messages add column if not exists channel_id text not null default '';
alter table public.chat_messages add column if not exists sender_id text not null default '';
create index if not exists idx_chat_messages_channel_id on public.chat_messages (channel_id);

create table if not exists public.notifications (
    id text primary key,
    recipient_user_id text not null default '',
    type text not null default 'INVITE',
    title text not null default '',
    body text not null default '',
    target_match_id text,
    target_channel_id text,
    is_read boolean not null default false,
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.notifications add column if not exists recipient_user_id text not null default '';
create index if not exists idx_notifications_recipient on public.notifications (recipient_user_id);

create table if not exists public.content_reports (
    id text primary key,
    reporter_user_id text not null default '',
    reporter_name text not null default '',
    target_message_id text not null default '',
    target_channel_id text not null default '',
    target_text text not null default '',
    reported_user_id text not null default '',
    reported_user_name text not null default '',
    reason text not null default '',
    status text not null default 'OPEN',
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.content_reports add column if not exists reporter_user_id text not null default '';

create table if not exists public.team_join_requests (
    id text primary key,
    team_id text not null default '',
    team_name text not null default '',
    team_location text not null default '',
    team_category text not null default '',
    captain_id text not null default '',
    captain_username text not null default '',
    player_user_id text not null default '',
    player_username text not null default '',
    status text not null default 'PENDING',
    message text not null default '',
    created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.team_join_requests add column if not exists team_id text not null default '';
alter table public.team_join_requests add column if not exists captain_id text not null default '';
alter table public.team_join_requests add column if not exists player_user_id text not null default '';
alter table public.team_join_requests add column if not exists status text not null default 'PENDING';

create index if not exists idx_team_join_requests_player on public.team_join_requests (player_user_id);
create index if not exists idx_team_join_requests_team on public.team_join_requests (team_id);

-- 2. Helper Functions & Auth Trigger ------------------------------------------

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select coalesce(
        lower(auth.jwt() ->> 'email') = 'zaidanraja390@gmail.com',
        false
    ) or exists (
        select 1
        from public.users u
        where u.id::text = auth.uid()::text
          and u.role = 'ADMIN'
          and u.is_suspended = false
    );
$$;

create or replace function public.can_score_match(m public.matches)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select
        public.is_admin()
        or position(auth.uid()::text in coalesce(m.authorized_scorer_ids_csv, '')) > 0
        or exists (
            select 1
            from public.teams t
            where (t.id::text = m.home_team_id::text or t.id::text = m.away_team_id::text)
              and t.captain_id::text = auth.uid()::text
        )
        or exists (
            select 1
            from public.players p
            where (p.team_id::text = m.home_team_id::text or p.team_id::text = m.away_team_id::text)
              and p.user_id::text = auth.uid()::text
              and p.is_authorized_scorer = true
        );
$$;

-- Allows signing in with @username without exposing users' private emails publicly
create or replace function public.resolve_login_email(p_identifier text)
returns text
language plpgsql
security definer
set search_path = public, auth
as $$
declare
    clean_handle text := ltrim(trim(coalesce(p_identifier, '')), '@');
    found_email text;
begin
    if clean_handle = '' then
        return null;
    end if;

    select au.email into found_email
    from auth.users au
    join public.users u on u.id::text = au.id::text
    where lower(u.username) = lower(clean_handle)
    limit 1;

    return found_email;
end;
$$;

grant execute on function public.resolve_login_email(text) to anon, authenticated;

create or replace function public.is_username_available(p_username text)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
    select not exists (
        select 1
        from public.users u
        where lower(u.username) = lower(ltrim(trim(coalesce(p_username, '')), '@'))
    );
$$;

grant execute on function public.is_username_available(text) to anon, authenticated;

-- Sync initial profile when an auth user is created (handles both text and uuid id columns)
create or replace function public.handle_new_auth_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
    meta jsonb := coalesce(new.raw_user_meta_data, '{}'::jsonb);
    base_handle text := coalesce(
        nullif(meta ->> 'username', ''),
        regexp_replace(split_part(coalesce(new.email, 'player'), '@', 1), '[^a-zA-Z0-9_.]', '_', 'g')
    );
    resolved_role text := case
        when lower(coalesce(new.email, '')) = 'zaidanraja390@gmail.com' then 'ADMIN'
        when coalesce(meta ->> 'role', '') = 'CAPTAIN' then 'CAPTAIN'
        else 'PLAYER'
    end;
    id_is_uuid boolean;
begin
    select exists (
        select 1
        from information_schema.columns
        where table_schema = 'public'
          and table_name = 'users'
          and column_name = 'id'
          and udt_name = 'uuid'
    ) into id_is_uuid;

    if id_is_uuid then
        insert into public.users (
            id, name, username, role, avatar_uri, location, player_role, batting_style, bowling_style
        ) values (
            new.id,
            coalesce(nullif(meta ->> 'name', ''), base_handle),
            base_handle,
            resolved_role,
            nullif(meta ->> 'avatar_uri', ''),
            coalesce(meta ->> 'location', ''),
            coalesce(nullif(meta ->> 'player_role', ''), 'ALL_ROUNDER'),
            coalesce(nullif(meta ->> 'batting_style', ''), 'Right-hand bat'),
            coalesce(nullif(meta ->> 'bowling_style', ''), 'Right-arm medium')
        )
        on conflict (id) do nothing;
    else
        insert into public.users (
            id, name, username, role, avatar_uri, location, player_role, batting_style, bowling_style
        ) values (
            new.id::text,
            coalesce(nullif(meta ->> 'name', ''), base_handle),
            base_handle,
            resolved_role,
            nullif(meta ->> 'avatar_uri', ''),
            coalesce(meta ->> 'location', ''),
            coalesce(nullif(meta ->> 'player_role', ''), 'ALL_ROUNDER'),
            coalesce(nullif(meta ->> 'batting_style', ''), 'Right-hand bat'),
            coalesce(nullif(meta ->> 'bowling_style', ''), 'Right-arm medium')
        )
        on conflict (id) do nothing;
    end if;

    return new;
end;
$$;

do $$
begin
    drop trigger if exists on_auth_user_created on auth.users;
    create trigger on_auth_user_created
        after insert on auth.users
        for each row execute function public.handle_new_auth_user();
exception
    when insufficient_privilege then
        null;
end $$;

-- 3. Row Level Security (RLS) -------------------------------------------------

alter table public.users enable row level security;
alter table public.teams enable row level security;
alter table public.players enable row level security;
alter table public.matches enable row level security;
alter table public.ball_events enable row level security;
alter table public.player_match_stats enable row level security;
alter table public.chat_messages enable row level security;
alter table public.notifications enable row level security;
alter table public.content_reports enable row level security;
alter table public.team_join_requests enable row level security;

-- Users
drop policy if exists "users_select_authenticated" on public.users;
create policy "users_select_authenticated" on public.users
    for select to authenticated using (true);

drop policy if exists "users_insert_self" on public.users;
create policy "users_insert_self" on public.users
    for insert to authenticated with check (auth.uid()::text = id::text);

drop policy if exists "users_update_self_captain_admin" on public.users;
create policy "users_update_self_captain_admin" on public.users
    for update to authenticated using (
        auth.uid()::text = id::text
        or public.is_admin()
        or exists (
            select 1 from public.teams t
            where t.id::text = public.users.team_id::text and t.captain_id::text = auth.uid()::text
        )
    )
    with check (
        auth.uid()::text = id::text
        or public.is_admin()
        or public.users.team_id is null
        or exists (
            select 1 from public.teams t
            where t.id::text = public.users.team_id::text and t.captain_id::text = auth.uid()::text
        )
    );

-- Teams
drop policy if exists "teams_select_authenticated" on public.teams;
create policy "teams_select_authenticated" on public.teams
    for select to authenticated using (true);

drop policy if exists "teams_insert_captain" on public.teams;
create policy "teams_insert_captain" on public.teams
    for insert to authenticated with check (auth.uid()::text = captain_id::text);

drop policy if exists "teams_update_captain_scorer_admin" on public.teams;
create policy "teams_update_captain_scorer_admin" on public.teams
    for update to authenticated using (
        auth.uid()::text = captain_id::text
        or public.is_admin()
        or exists (
            select 1 from public.matches m
            where (m.home_team_id::text = public.teams.id::text or m.away_team_id::text = public.teams.id::text)
              and public.can_score_match(m)
        )
    );

drop policy if exists "teams_delete_captain_admin" on public.teams;
create policy "teams_delete_captain_admin" on public.teams
    for delete to authenticated using (auth.uid()::text = captain_id::text or public.is_admin());

-- Players
drop policy if exists "players_select_authenticated" on public.players;
create policy "players_select_authenticated" on public.players
    for select to authenticated using (true);

drop policy if exists "players_insert_captain_or_invitee" on public.players;
create policy "players_insert_captain_or_invitee" on public.players
    for insert to authenticated with check (
        public.is_admin()
        or exists (
            select 1 from public.teams t
            where t.id::text = public.players.team_id::text and t.captain_id::text = auth.uid()::text
        )
        or (
            public.players.user_id::text = auth.uid()::text
            and exists (
                select 1 from public.team_join_requests r
                where r.team_id::text = public.players.team_id::text
                  and r.player_user_id::text = auth.uid()::text
                  and r.status in ('PENDING', 'ACCEPTED')
            )
        )
    );

drop policy if exists "players_update_authorized" on public.players;
create policy "players_update_authorized" on public.players
    for update to authenticated using (
        public.is_admin()
        or public.players.user_id::text = auth.uid()::text
        or exists (
            select 1 from public.teams t
            where t.id::text = public.players.team_id::text and t.captain_id::text = auth.uid()::text
        )
        or exists (
            select 1 from public.matches m
            where (m.home_team_id::text = public.players.team_id::text or m.away_team_id::text = public.players.team_id::text)
              and public.can_score_match(m)
        )
    );

drop policy if exists "players_delete_captain_admin" on public.players;
create policy "players_delete_captain_admin" on public.players
    for delete to authenticated using (
        public.is_admin()
        or exists (
            select 1 from public.teams t
            where t.id::text = public.players.team_id::text and t.captain_id::text = auth.uid()::text
        )
    );

-- Team Join Requests
drop policy if exists "join_requests_select_participants" on public.team_join_requests;
create policy "join_requests_select_participants" on public.team_join_requests
    for select to authenticated using (
        auth.uid()::text = captain_id::text
        or auth.uid()::text = player_user_id::text
        or public.is_admin()
    );

drop policy if exists "join_requests_insert_captain" on public.team_join_requests;
create policy "join_requests_insert_captain" on public.team_join_requests
    for insert to authenticated with check (
        auth.uid()::text = captain_id::text
        and exists (
            select 1 from public.teams t
            where t.id::text = public.team_join_requests.team_id::text and t.captain_id::text = auth.uid()::text
        )
    );

drop policy if exists "join_requests_update_participants" on public.team_join_requests;
create policy "join_requests_update_participants" on public.team_join_requests
    for update to authenticated using (
        auth.uid()::text = captain_id::text
        or auth.uid()::text = player_user_id::text
        or public.is_admin()
    );

drop policy if exists "join_requests_delete_captain_admin" on public.team_join_requests;
create policy "join_requests_delete_captain_admin" on public.team_join_requests
    for delete to authenticated using (auth.uid()::text = captain_id::text or public.is_admin());

-- Matches
drop policy if exists "matches_select_authenticated" on public.matches;
create policy "matches_select_authenticated" on public.matches
    for select to authenticated using (true);

drop policy if exists "matches_insert_proposer" on public.matches;
create policy "matches_insert_proposer" on public.matches
    for insert to authenticated with check (auth.uid()::text = proposer_captain_id::text);

drop policy if exists "matches_update_participants" on public.matches;
create policy "matches_update_participants" on public.matches
    for update to authenticated using (
        public.can_score_match(matches)
        or exists (
            select 1 from public.teams t
            where (t.id::text = public.matches.home_team_id::text or t.id::text = public.matches.away_team_id::text)
              and t.captain_id::text = auth.uid()::text
        )
    );

drop policy if exists "matches_delete_captains_admin" on public.matches;
create policy "matches_delete_captains_admin" on public.matches
    for delete to authenticated using (
        public.is_admin()
        or exists (
            select 1 from public.teams t
            where (t.id::text = public.matches.home_team_id::text or t.id::text = public.matches.away_team_id::text)
              and t.captain_id::text = auth.uid()::text
        )
    );

-- Ball Events & Match Stats
drop policy if exists "ball_events_select_authenticated" on public.ball_events;
create policy "ball_events_select_authenticated" on public.ball_events
    for select to authenticated using (true);

drop policy if exists "ball_events_write_scorers" on public.ball_events;
create policy "ball_events_write_scorers" on public.ball_events
    for all to authenticated using (
        exists (
            select 1 from public.matches m
            where m.id::text = public.ball_events.match_id::text and public.can_score_match(m)
        )
    )
    with check (
        exists (
            select 1 from public.matches m
            where m.id::text = public.ball_events.match_id::text and public.can_score_match(m)
        )
    );

drop policy if exists "player_match_stats_select_authenticated" on public.player_match_stats;
create policy "player_match_stats_select_authenticated" on public.player_match_stats
    for select to authenticated using (true);

drop policy if exists "player_match_stats_write_scorers" on public.player_match_stats;
create policy "player_match_stats_write_scorers" on public.player_match_stats
    for all to authenticated using (
        exists (
            select 1 from public.matches m
            where m.id::text = public.player_match_stats.match_id::text and public.can_score_match(m)
        )
    )
    with check (
        exists (
            select 1 from public.matches m
            where m.id::text = public.player_match_stats.match_id::text and public.can_score_match(m)
        )
    );

-- Chat Messages
drop policy if exists "chat_messages_select_authenticated" on public.chat_messages;
create policy "chat_messages_select_authenticated" on public.chat_messages
    for select to authenticated using (true);

drop policy if exists "chat_messages_insert_sender" on public.chat_messages;
create policy "chat_messages_insert_sender" on public.chat_messages
    for insert to authenticated with check (auth.uid()::text = sender_id::text);

drop policy if exists "chat_messages_update_delete_mod" on public.chat_messages;
create policy "chat_messages_update_delete_mod" on public.chat_messages
    for update to authenticated using (
        auth.uid()::text = sender_id::text
        or public.is_admin()
        or exists (
            select 1 from public.teams t
            where t.id::text = public.chat_messages.channel_id::text and t.captain_id::text = auth.uid()::text
        )
    );

drop policy if exists "chat_messages_delete_mod" on public.chat_messages;
create policy "chat_messages_delete_mod" on public.chat_messages
    for delete to authenticated using (
        auth.uid()::text = sender_id::text
        or public.is_admin()
        or exists (
            select 1 from public.teams t
            where t.id::text = public.chat_messages.channel_id::text and t.captain_id::text = auth.uid()::text
        )
    );

-- Notifications
drop policy if exists "notifications_select_recipient" on public.notifications;
create policy "notifications_select_recipient" on public.notifications
    for select to authenticated using (
        recipient_user_id::text = auth.uid()::text
        or recipient_user_id::text = 'ALL'
        or public.is_admin()
    );

drop policy if exists "notifications_insert_authenticated" on public.notifications;
create policy "notifications_insert_authenticated" on public.notifications
    for insert to authenticated with check (true);

drop policy if exists "notifications_update_recipient" on public.notifications;
create policy "notifications_update_recipient" on public.notifications
    for update to authenticated using (
        recipient_user_id::text = auth.uid()::text
        or recipient_user_id::text = 'ALL'
        or public.is_admin()
    );

-- Content Reports
drop policy if exists "content_reports_select_reporter_admin" on public.content_reports;
create policy "content_reports_select_reporter_admin" on public.content_reports
    for select to authenticated using (
        reporter_user_id::text = auth.uid()::text or public.is_admin()
    );

drop policy if exists "content_reports_insert_reporter" on public.content_reports;
create policy "content_reports_insert_reporter" on public.content_reports
    for insert to authenticated with check (reporter_user_id::text = auth.uid()::text);

drop policy if exists "content_reports_update_admin" on public.content_reports;
create policy "content_reports_update_admin" on public.content_reports
    for update to authenticated using (public.is_admin());

-- 4. Storage Bucket for Player Avatars, Team Crests & Chat Images -------------

insert into storage.buckets (id, name, public)
values ('cricketers-media', 'cricketers-media', true)
on conflict (id) do nothing;

do $$
begin
    drop policy if exists "cricketers_media_public_read" on storage.objects;
    create policy "cricketers_media_public_read" on storage.objects
        for select to public using (bucket_id = 'cricketers-media');

    drop policy if exists "cricketers_media_auth_upload" on storage.objects;
    create policy "cricketers_media_auth_upload" on storage.objects
        for insert to authenticated with check (bucket_id = 'cricketers-media');
exception
    when insufficient_privilege then
        null;
end $$;

-- 5. Enable Supabase Realtime -------------------------------------------------

do $$
declare
    tbl text;
    is_all_tables boolean := false;
    tables text[] := array[
        'users',
        'teams',
        'players',
        'matches',
        'ball_events',
        'player_match_stats',
        'chat_messages',
        'notifications',
        'content_reports',
        'team_join_requests'
    ];
begin
    select coalesce(puballtables, false)
    into is_all_tables
    from pg_publication
    where pubname = 'supabase_realtime';

    if not found or is_all_tables then
        return;
    end if;

    foreach tbl in array tables loop
        if not exists (
            select 1
            from pg_publication_tables
            where pubname = 'supabase_realtime'
              and schemaname = 'public'
              and tablename = tbl
        ) then
            execute format('alter publication supabase_realtime add table public.%I', tbl);
        end if;
    end loop;
end $$;
```
