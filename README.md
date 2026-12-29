# FourpdaMcp — MCP server for 4PDA topics

Java 21, Maven, [MCP Java SDK](https://github.com/modelcontextprotocol/java-sdk) 2.2.1 (no Spring, stdio transport), jsoup, Jackson.

Cloudflare on 4pda.to lets the page through when the request looks like Chrome over HTTP/2, so the
HTTP client is the plain JDK `HttpClient` — no TLS impersonation, no artificial delays between
requests. Pacing is done by a fixed pool of worker threads; the pool size is the only knob.

## Tools

- `get_header(topicId)` — pinned header post of the topic.
- `get_post(topicId, postIds)` — one or more posts; `postIds` is an array of post numbers from the markdown output, 4PDA post ids (pid) work too.
- `get_topic(topicId)` — the whole topic as one markdown document.
- `get_conversation(topicId, postId)` — the post plus every post that quotes or links to it, recursively.
- `cache_topic(topicId)` — full fetch of the topic into the local sqlite cache without returning the markdown; worth calling when many requests (especially conversation exploration) are planned.

Post format: `N. **author** hh:mm yyyy.MMM.dd` and the text below. Links to posts become `#N`,
spoilers are `<details><summary>…</summary>`, quotes are `> **#N author @ date**`, code is fenced.
`topicId` accepts a bare number or a topic URL. Nothing is written to disk: the markdown goes back
to the calling agent.

## Config (environment)

- `FOURPDA_THREADS` — worker threads for page requests (default 4, any n ≥ 1).
- `FOURPDA_TIMEOUT_SECONDS` — per-request timeout (default 45).
- `FOURPDA_CACHE_TTL_MINUTES` — how long a parsed topic stays in memory (default 30).
- `FOURPDA_MAX_WAIT_SECONDS` — longest `Retry-After` wait the server sleeps through (default 300); a longer one fails the call fast and is reported in the error.
- `FOURPDA_PROXY` — HTTP proxy for every request (`host:port` or `http://host:port`); `NO_PROXY` (default) = direct.
- `FOURPDA_CACHE_DIR` — directory for the per-topic sqlite caches `<topicId>.sqlite` (default `~/.cache/fourpda-mcp`).

## Build

JDK 21+ and Maven:

```bash
mvn package
java -jar target/fourpda-mcp.jar
```

A ready shaded jar is attached to the GitHub release (`v1.0.0`, asset `fourpda-mcp.jar`).

## Wiring into an MCP client

```json
"fourpda-mcp": {
  "command": "java",
  "args": ["-jar", "/path/to/fourpda-mcp.jar"],
  "env": {"FOURPDA_THREADS": "4"}
}
```

## Cache

Every fetched post is written to `<cacheDir>/<topicId>.sqlite`: the whole page goes in even when only one
post was asked for. Tables: `posts` (post id, number, author, date, markdown text), `links` (post number →
referenced post number, many-to-many), `ids` (post id ↔ number), `meta` (title, forum, total, saved_at).

- `get_post` / `get_header` answer from the cache when the post is there already;
- a full `get_topic` / `get_conversation` snapshot is reused from the cache while younger than
  `FOURPDA_CACHE_TTL_MINUTES`;
- the post id ↔ number index is seeded from `ids`, so later runs skip the page walk.

## Notes

- The printer view (`act=print&view=printer`, 500 posts per page) is the primary source; the regular
  view (20 posts per page) is a fallback, both render the same markdown.
- A topic's pid → post number index costs one request per 20 posts of the regular view, so the first
  `get_topic`/`get_conversation` of a topic is slower than the rest; the index and the parsed topic
  are cached in memory.
- Cloudflare answers bursts with `429` + `Retry-After`. The `Retry-After` is a shared barrier
  (`RetryGate`): one worker sees it, every worker waits in front of the same deadline, and no other
  request is sent meanwhile. A wait longer than `FOURPDA_MAX_WAIT_SECONDS` is not slept through: the
  call fails fast with the deadline in the error text.
