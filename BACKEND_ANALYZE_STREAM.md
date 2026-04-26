# Backend: streaming session analysis (SSE)

The Android client calls:

- **Method / path:** `POST /diagnostics/sessions/{id}/analyze/stream`
- **Headers:** `Accept: text/event-stream`, `Content-Type: application/json`, plus `Authorization: Bearer …` when the user is logged in.
- **Body (optional JSON):** `{ "currentRpm": …, "currentSpeed": …, "currentCoolantTemp": …, "currentVoltage": …, "currentDtcCodes": ["P0301", …] }` — omit or send nulls when no live OBD snapshot is available.

**Response:** `text/event-stream`. Each logical chunk:

- Lines starting with `data:` followed by JSON: `{"token":"..."}` for a piece of assistant text.
- A final line: `data: [DONE]` (JSON body optional after `data:`) to end the stream.

The server should load the full session (including stored readings) from the database, optionally merge the live snapshot from the request body, run the model, and stream tokens as Server-Sent Events.

**Client behavior:** The app concatenates `token` strings and renders them as markdown (`FtdMarkdown`). After the stream finishes successfully, it refreshes the session so `aiSummary` and related fields can match what was persisted server-side.

**Timeouts:** Long-running streams may require a longer HTTP read timeout on both client and server than typical REST calls.
