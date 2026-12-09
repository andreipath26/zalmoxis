# Hosted Deployment, Android Release Signing & Secrets Runbook

**Document Date:** 2026-12-09  
**Target Workflows:** [`.github/workflows/android-build.yml`](../../.github/workflows/android-build.yml), [`.github/workflows/bridge-deploy.yml`](../../.github/workflows/bridge-deploy.yml), [`scripts/configure-android-update-signing.sh`](../../scripts/configure-android-update-signing.sh), [`bridge/README.md`](../../bridge/README.md)  
**Operational Rule:** Never commit keystores, passwords, Cloudflare tokens, or account IDs into Git. Run key generation only on a trusted owner machine with encrypted offline backups.

---

## Part A: Persistent Android Release Signing & Google Play App Signing

### A.1 Key Architecture Strategy (Direct Signing Key vs. Play Upload Key)

Android enforces **identical signing certificate continuity** for every in-place APK update. Because Zalmoxis plans two distinct package IDs (`com.zalmoxis.app` Direct and `com.zalmoxis.app.play` Play):
1. **Direct Distribution Signing Key (`com.zalmoxis.app`):** Used by `.github/workflows/android-build.yml` to sign `zalmoxis-update.apk` published to GitHub Releases. **Loss of this key permanently prevents existing Direct users from updating in-place.** Keep encrypted offline backups across at least two separate secure locations.
2. **Google Play Upload Key (`com.zalmoxis.app.play`):** Used to sign `.aab` bundles uploaded to Play Console under **Google Play App Signing** (Google holds the authoritative App Signing Key and re-signs distributed APKs). Separating the Play Upload Key from the Direct Key limits blast radius—if the Upload Key is ever rotated or compromised, Google Play Console supports Upload Key reset without breaking existing Play installs.

### A.2 Option 1 — Automated Direct Key Setup via Repository Script (Recommended for Direct Channel)

The repository provides [`scripts/configure-android-update-signing.sh`](../../scripts/configure-android-update-signing.sh). Inspecting its implementation:
- Generates a `PKCS12` keystore (`RSA 3072`, `validity 36500` days, alias `zalmoxis-updates`, random 256-bit hex password via `openssl rand -hex 32`) under `${XDG_CONFIG_HOME:-$HOME/.config}/zalmoxis/update-signing/`.
- Uploads the exact 4 secrets consumed by `.github/workflows/android-build.yml` via `gh secret set`:
  - `ZALMOXIS_SIGNING_KEYSTORE_B64`
  - `ZALMOXIS_SIGNING_STORE_PASSWORD`
  - `ZALMOXIS_SIGNING_KEY_ALIAS`
  - `ZALMOXIS_SIGNING_KEY_PASSWORD`

Run on your **trusted local machine** (authenticated with `gh auth login`):
```bash
bash scripts/configure-android-update-signing.sh
```
Immediately back up **both** generated files (`zalmoxis-update-signing.p12` and `credentials.env`) to encrypted offline storage outside the repository.

### A.3 Option 2 — Manual Keystore Generation (`keytool`) & GitHub Secrets Configuration

Use this exact procedure when generating the **Play Upload Key** (or manually generating the Direct Key):

1. **Generate the PKCS12 Keystore (`keytool`):**
   ```bash
   umask 077
   mkdir -p ~/.secrets/zalmoxis-signing
   keytool -genkeypair -v \
     -storetype PKCS12 \
     -keystore ~/.secrets/zalmoxis-signing/zalmoxis-play-upload.p12 \
     -alias zalmoxis-play-upload \
     -keyalg RSA \
     -keysize 4096 \
     -validity 10950 \
     -dname "CN=Zalmoxis Play Upload, O=Zalmoxis, C=FR"
   ```
   *(Enter strong unique passwords when prompted; store them in a password manager alongside an encrypted backup of the `.p12` file.)*

2. **Encode Keystore to Single-Line Base64 (No Line Breaks):**
   ```bash
   base64 < ~/.secrets/zalmoxis-signing/zalmoxis-play-upload.p12 | tr -d '\n' > /tmp/ks.b64
   # Copy /tmp/ks.b64 into secret, then shred/rm /tmp/ks.b64
   ```

3. **Set the 4 Required GitHub Repository Secrets** (`Settings -> Secrets and variables -> Actions -> Repository secrets`, or via `gh secret set` scoped to `andreipath26/zalmoxis`):

   | GitHub Secret Name | Value | Consumed By |
   | :--- | :--- | :--- |
   | `ZALMOXIS_SIGNING_KEYSTORE_B64` | Single-line Base64 contents of `.p12` / `.jks` keystore | `.github/workflows/android-build.yml` (`Prepare persistent signing key` step) |
   | `ZALMOXIS_SIGNING_STORE_PASSWORD` | Keystore password | `android/app/build.gradle.kts` (`ZALMOXIS_KEYSTORE_PASSWORD`) |
   | `ZALMOXIS_SIGNING_KEY_ALIAS` | Key alias (e.g. `zalmoxis-updates` or `zalmoxis-play-upload`) | `android/app/build.gradle.kts` (`ZALMOXIS_KEY_ALIAS`) |
   | `ZALMOXIS_SIGNING_KEY_PASSWORD` | Key entry password (same as store password for PKCS12) | `android/app/build.gradle.kts` (`ZALMOXIS_KEY_PASSWORD`) |

   *(Note: When `play` and `direct` flavors are added, use distinct secret prefixes such as `ZALMOXIS_PLAY_UPLOAD_*` for the Play AAB workflow while keeping `ZALMOXIS_SIGNING_*` dedicated to the Direct APK workflow so keys never collide.)*

### A.4 Enabling Google Play App Signing
1. Create the application in **Google Play Console** (`Zalmoxis`, Default language `English (United States)` or `French (France)`).
2. Navigate to **Test and release -> Setup -> App signing** (or **App integrity**).
3. Choose **Let Google manage and protect your app signing key** (mandatory for all new Google Play apps since 2021).
4. Build the Play App Bundle (once the `play` flavor is merged into `build.gradle.kts`):
   ```bash
   cd android
   ZALMOXIS_KEYSTORE_PATH=~/.secrets/zalmoxis-signing/zalmoxis-play-upload.p12 \
   ZALMOXIS_KEYSTORE_PASSWORD="..." \
   ZALMOXIS_KEY_ALIAS="zalmoxis-play-upload" \
   ZALMOXIS_KEY_PASSWORD="..." \
     ./gradlew :app:bundlePlayRelease --no-daemon
   ```
5. Verify signature and 16 KB alignment before uploading to the **Closed testing** track:
   ```bash
   jarsigner -verify -verbose -certs android/app/build/outputs/bundle/playRelease/app-play-release.aab
   ```
6. Export and archive the **Upload Certificate PEM** (`keytool -export -rfc -keystore ... -alias ... -file upload_certificate.pem`) and record Google Play's **App Signing Key SHA-256** fingerprint from Play Console.

### A.5 Verifying Two Successive Persistently Signed Direct APKs / Play AABs

Execute this continuity verification **before** announcing any public download or Play test:

#### Direct APK Continuity Verification (`com.zalmoxis.app`)
1. Trigger Build #1 on `main` (push or `workflow_dispatch` on `android-build.yml`, run number `N`, `versionCode = 100000 + N`).
2. Confirm job `publish_update` succeeds and creates GitHub pre-release `android-build-N` containing `zalmoxis-update.apk`.
3. Download `zalmoxis-update.apk` (Build #1) and inspect its certificate fingerprint:
   ```bash
   "$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --print-certs zalmoxis-update-N.apk
   ```
   Confirm the SHA-256 certificate digest matches your offline keystore (`keytool -list -v -keystore ...`) and is **NOT** an ephemeral CI test certificate.
4. Install Build #1 onto a physical Android device (`adb install zalmoxis-update-N.apk`), create 1 test commitment on **Today**, and save 1 test fact in **Knowledge**.
5. Trigger Build #2 on `main` (run number `N+1`, `versionCode = 100000 + N + 1`) and download `zalmoxis-update-(N+1).apk`.
6. Verify identical signer SHA-256 via `apksigner verify --print-certs zalmoxis-update-(N+1).apk`.
7. Perform **in-place update** either via the app's **Workspace -> Settings -> App updates -> Check for updates -> Download verified update -> Install update** (`GitHubAppUpdates`) or via `adb install -r zalmoxis-update-(N+1).apk`.
8. **Pass Criterion:** Android installs `N+1` cleanly without uninstalling `N`, `installedVersion` increments from `100000+N` to `100000+N+1`, and both the saved fact and Today commitment survive intact.

#### Play AAB Continuity Verification (`com.zalmoxis.app.play`)
1. Upload Play Release AAB #1 (`versionCode = V`) to Play Console **Internal testing** (or **Closed testing**), install on a test phone via Play Store opt-in link, and create 1 test fact + commitment.
2. Increment `versionCode` to `V + 1`, assemble Play Release AAB #2 signed with the identical Upload Key, verify with `jarsigner -verify` (and `bundletool validate --bundle=app-play-release.aab`), and upload to the same Play testing track.
3. Update the app from Google Play Store on the test phone and confirm version updates cleanly (`V -> V + 1`) with intact SQLite memory.

---

## Part B: Hosted Cloudflare Bridge Deployment (`bridge/`)

Follow these exact steps to provision and deploy [`.github/workflows/bridge-deploy.yml`](../../.github/workflows/bridge-deploy.yml). Note that `bridge/` uses **Cloudflare Workers + Access + OAuth 2.1 + D1 + KV** and **requires zero LLM API keys**.

### B.1 Provision Cloudflare Resources (One-Time Account Setup)

1. **Create Workers KV Namespace & D1 Database** (via Cloudflare Dashboard or Wrangler CLI):
   ```bash
   npx wrangler login
   npx wrangler kv namespace create OAUTH_KV
   npx wrangler d1 create zalmoxis-bridge
   ```
   Record the UUIDs returned for `OAUTH_KV` (`ZALMOXIS_OAUTH_KV_ID`) and `zalmoxis-bridge` (`ZALMOXIS_BRIDGE_D1_ID`).

2. **Deploy Worker Placeholders / Reserve `workers.dev` or Custom Domain Hostnames:**
   Determine the exact HTTPS origins:
   - Auth Worker URL: e.g. `https://zalmoxis-auth.<your-subdomain>.workers.dev` (no trailing slash)
   - MCP Worker URL: e.g. `https://zalmoxis-mcp.<your-subdomain>.workers.dev/mcp` (**must end in `/mcp`** per `.github/workflows/bridge-deploy.yml` line 48)

3. **Configure Cloudflare Zero Trust / Access Policy (CRITICAL PATH RULE):**
   - Create a Self-Hosted Access Application in **Cloudflare Zero Trust -> Access -> Applications**.
   - Restrict the application path **strictly to `/authorize`** on the Auth Worker hostname (`zalmoxis-auth.<subdomain>.workers.dev/authorize`).
   - **NEVER** put Cloudflare Access in front of `/oauth/token`, `/oauth/register`, `/.well-known/*`, or the MCP Worker (`/mcp`), or OAuth discovery, PKCE token exchange, and MCP clients will fail with Access login redirects.
   - Set an explicit Access Policy allowing **only your own identity/email** (e.g., One-Time Email PIN or your SSO provider).
   - Copy your team domain (`<team>.cloudflareaccess.com`) and the application's **Application Audience (`AUD`) Tag**.

4. **Create Scoped Cloudflare API Token:**
   In Cloudflare Dashboard -> **My Profile -> API Tokens -> Create Custom Token**, grant minimum required permissions:
   - `Account -> Workers Scripts -> Edit`
   - `Account -> Workers KV Storage -> Edit`
   - `Account -> D1 -> Edit`
   - `Account -> Account Settings -> Read`
   Copy the API Token and your `CLOUDFLARE_ACCOUNT_ID`.

### B.2 Configure GitHub Environment, Secrets & Variables

In GitHub repository `andreipath26/zalmoxis` -> **Settings -> Environments**, create environment **`zalmoxis-bridge`** (recommended: enable *Required reviewers* so no accidental workflow trigger deploys infrastructure without approval).

Under repository or `zalmoxis-bridge` environment **Secrets** & **Variables**, configure all 8 required entries checked by `.github/workflows/bridge-deploy.yml`:

| Type | Exact Name | Value Format / Example | Purpose |
| :--- | :--- | :--- | :--- |
| **Secret** | `CLOUDFLARE_API_TOKEN` | Cloudflare custom API token | Authorizes `wrangler deploy` & `wrangler d1 execute` |
| **Secret** | `CLOUDFLARE_ACCOUNT_ID` | 32-char Cloudflare account hex ID | Target Cloudflare account |
| **Variable** | `ZALMOXIS_AUTH_URL` | `https://zalmoxis-auth.<subdomain>.workers.dev` | OAuth 2.1 issuer origin (`ISSUER`) |
| **Variable** | `ZALMOXIS_MCP_URL` | `https://zalmoxis-mcp.<subdomain>.workers.dev/mcp` | OAuth resource URL (**must end in `/mcp`**) |
| **Variable** | `ZALMOXIS_ACCESS_TEAM_DOMAIN` | `<team>.cloudflareaccess.com` | Access JWKS verification domain (`bridge/auth-server/src/index.ts`) |
| **Variable** | `ZALMOXIS_ACCESS_AUD` | 64-char Access `AUD` tag | Validates `cf-access-jwt-assertion` audience |
| **Variable** | `ZALMOXIS_OAUTH_KV_ID` | Cloudflare KV namespace ID | `OAUTH_KV` binding for OAuth state/tokens |
| **Variable** | `ZALMOXIS_BRIDGE_D1_ID` | Cloudflare D1 database UUID | `DB` binding for `zalmoxis-bridge` |

### B.3 Trigger & Verify `.github/workflows/bridge-deploy.yml`

1. Open GitHub **Actions -> Deploy secure agent bridge -> Run workflow**.
2. Set `confirmation` = **`DEPLOY`** (note: `CANCEL` is a safe no-op; missing any of the 8 secrets/vars fails closed before deployment).
3. Observe job steps:
   - Installs and runs `npm run typecheck` on `bridge/auth-server` and `npm run typecheck` + `npm test` on `bridge/mcp-server`.
   - Synthesizes `wrangler.jsonc` files dynamically without checking secrets into Git.
   - Deploys `zalmoxis-auth` first.
   - Checks remote D1 schema idempotently and applies `0001_init.sql`, `0002_oauth_pairing.sql`, and `0003_client_isolation.sql` once.
   - Deploys `zalmoxis-mcp` (with `AUTH_SERVER` service binding and daily `0 4 * * *` cron cleanup).

### B.4 Post-Deployment Smoke & Security Verification

Run these exact checks immediately after the first successful deployment:

1. **Readiness Check (`/health`):**
   ```bash
   curl -i https://zalmoxis-mcp.<subdomain>.workers.dev/health
   # Expected: HTTP 200 {"service":"zalmoxis-mcp","status":"ready"}
   ```
2. **Fail-Closed Unauthenticated MCP Challenge:**
   ```bash
   curl -i -X POST https://zalmoxis-mcp.<subdomain>.workers.dev/mcp \
     -H "Content-Type: application/json" \
     -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'
   # Expected: HTTP 401 with WWW-Authenticate Bearer / resource metadata (MUST NOT return tools)
   ```
3. **Access & OAuth Consent Flow:**
   Connect a standards-compliant MCP client (or MCP Inspector) to `https://zalmoxis-mcp.<subdomain>.workers.dev/mcp`. Confirm browser redirects through Cloudflare Access login on `/authorize`, validates JWT, displays CSRF-protected Zalmoxis consent screen (`Approve connection`), and issues PKCE OAuth tokens.
4. **Single-Use Android Pairing & Round-Trip:**
   - Call MCP tool `create_pairing_code(provider="claude")` (or `"deepseek"`, `"chatgpt"`, `"other"`).
   - Enter the 15-minute pairing code + MCP base URL into **Zalmoxis Android -> Workspace -> Agent Bridge**.
   - Call `send_task(message="Test ping")` -> approve/reply in Android -> verify `list_replies` receives the response.
   - Test `revoke_bridge(confirm=true)` and verify queued messages are deleted (`messages_deleted: true`) and subsequent phone/MCP polls return unauthorized/not paired.
5. **Mandatory Operational Security Disclosure:**
   - As documented in [`bridge/README.md`](../../bridge/README.md#L33) and [`0001_init.sql`](../../bridge/migrations/0001_init.sql), `messages.body` in D1 is stored in **plaintext** until its 24-hour TTL purge (`0 4 * * *` cron). Do **not** relay confidential financial, legal, medical, or personal Knowledge payloads through the hosted D1 bridge until full client-to-client E2EE envelope transport is enforced across the MCP Worker.
