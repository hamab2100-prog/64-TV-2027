# 64 TV subscriber client integration

The administrator application owns subscriber creation and content assignment. The future viewer-only application must use the subscriber endpoints below and must never contain a Supabase secret/service-role key.

## Authentication

Call `POST /functions/v1/subscriber-auth-api` with the publishable API key.

Login request:

```json
{
  "action": "login",
  "username": "subscriber_name",
  "password": "the-user-password"
}
```

The response contains an opaque session access token, expiry, and the subscriber's plan. Subscriber credentials are app-native username/password credentials; they are not represented by synthetic email addresses or Supabase Auth users.

Refresh request:

```json
{
  "action": "refresh",
  "session_token": "..."
}
```

Logout request:

```json
{
  "action": "logout",
  "session_token": "..."
}
```

The server rotates the session token on refresh and stores only its SHA-256 hash. Store the returned token using the platform's secure credential storage. Never log passwords or session tokens.

## Subscriber catalog

Call `GET /functions/v1/subscriber-catalog-api` with:

- `apikey: <publishable-key>`
- `Authorization: Bearer <subscriber-access-token>`

The response contains only the live channels and movie/series catalog items granted to that subscriber. It also includes the active subscription plan and expiry. An empty list means no content has been assigned yet; it does not mean the account is invalid.

## Playback

Use `POST /functions/v1/playback-api` with the subscriber bearer token for all playback operations:

- Movies/series: `issue_content` with `content_id`, then `resolve_content` with the returned short-lived token.
- Live TV: `resolve_all` with `channel_id`, or `servers` and `issue` when selecting a specific source; resolve the issued token with `resolve`.

Every issue and resolve request is checked against the current subscription state and entitlement list. Tokens are bound to the authenticated user and stop resolving after expiry, suspension, or entitlement removal.

For CS3 media, a resolved source may have `type: "plugin_ref"` and a `cs3://` URL. The viewer app must decode that reference and resolve it locally through the same approved CS3 runtime. It must not treat the reference as a normal HTTPS stream URL.

## Subscription plans

The administrator API accepts these plan identifiers:

| Identifier | Duration |
| --- | --- |
| `month_1` | 1 month |
| `months_3` | 3 months |
| `months_6` | 6 months |
| `year_1` | 12 months |
| `lifetime` | No expiry |

A suspended or expired account cannot sign in, fetch its subscriber catalog, or issue/resolve playback.

## Administrator API

Only the existing Admin Room session may call `POST /functions/v1/subscriber-admin-api`. Supported actions include:

- `catalog`
- `accounts.list`
- `accounts.get`
- `accounts.create`
- `accounts.update`
- `accounts.set_content`
- `accounts.reset_password`

The administrator API stores a salted PBKDF2-SHA256 password hash (310,000 iterations) and salt, never the original password. Subscriber sessions are random opaque tokens; only their SHA-256 hashes are stored. The administrator must communicate the chosen username and initial password to the subscriber through a separate trusted channel.
