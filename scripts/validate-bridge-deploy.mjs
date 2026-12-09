#!/usr/bin/env node
/**
 * Local deployment configuration & smoke validator for the Zalmoxis Cloudflare MCP bridge.
 *
 * Validates:
 * - .github/workflows/bridge-deploy.yml
 * - bridge/auth-server/package.json & bridge/mcp-server/package.json
 * - bridge/migrations/{0001_init.sql,0002_oauth_pairing.sql,0003_client_isolation.sql}
 * - Required deployment secrets/vars, HTTPS/loopback guards, and OAuth resource metadata rules
 * - Local smoke validation of generated Wrangler worker configurations (no Cloudflare credentials required)
 */

import { existsSync, readFileSync, realpathSync } from "node:fs";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
export const DEFAULT_REPO_ROOT = path.resolve(__dirname, "..");

export const REQUIRED_SECRETS_AND_VARS = Object.freeze([
  { key: "CLOUDFLARE_API_TOKEN", workflowRef: "secrets.CLOUDFLARE_API_TOKEN", envAlias: "CLOUDFLARE_API_TOKEN" },
  { key: "CLOUDFLARE_ACCOUNT_ID", workflowRef: "secrets.CLOUDFLARE_ACCOUNT_ID", envAlias: "CLOUDFLARE_ACCOUNT_ID" },
  { key: "ZALMOXIS_AUTH_URL", workflowRef: "vars.ZALMOXIS_AUTH_URL", envAlias: "AUTH_URL" },
  { key: "ZALMOXIS_MCP_URL", workflowRef: "vars.ZALMOXIS_MCP_URL", envAlias: "MCP_URL" },
  { key: "ZALMOXIS_ACCESS_TEAM_DOMAIN", workflowRef: "vars.ZALMOXIS_ACCESS_TEAM_DOMAIN", envAlias: "ACCESS_TEAM_DOMAIN" },
  { key: "ZALMOXIS_ACCESS_AUD", workflowRef: "vars.ZALMOXIS_ACCESS_AUD", envAlias: "ACCESS_AUD" },
  { key: "ZALMOXIS_OAUTH_KV_ID", workflowRef: "vars.ZALMOXIS_OAUTH_KV_ID", envAlias: "OAUTH_KV_ID" },
  { key: "ZALMOXIS_BRIDGE_D1_ID", workflowRef: "vars.ZALMOXIS_BRIDGE_D1_ID", envAlias: "BRIDGE_D1_ID" },
]);

const PLACEHOLDER_PATTERN = /^(?:YOUR[-_]|REPLACE_WITH_|CLOUDFLARE-ACCESS-APP-AUDIENCE)/i;
const FORBIDDEN_SECRET_VAR_NAMES = new Set([
  "CLOUDFLARE_API_TOKEN",
  "CLOUDFLARE_ACCOUNT_ID",
  "OPENAI_API_KEY",
  "ANTHROPIC_API_KEY",
  "DEEPSEEK_API_KEY",
  "GEMINI_API_KEY",
  "GOOGLE_API_KEY",
]);

function stripBrackets(hostname) {
  const lower = String(hostname || "").trim().toLowerCase();
  return lower.startsWith("[") && lower.endsWith("]") ? lower.slice(1, -1) : lower;
}

function parseIpv4(host) {
  const parts = host.split(".");
  if (parts.length !== 4) return null;
  const nums = [];
  for (const part of parts) {
    if (!/^\d{1,3}$/.test(part)) return null;
    const n = Number(part);
    if (!Number.isInteger(n) || n < 0 || n > 255) return null;
    nums.push(n);
  }
  return nums;
}

export function isLoopbackHost(hostname) {
  const h = stripBrackets(hostname);
  if (!h) return false;
  if (h === "localhost" || h.endsWith(".localhost") || h === "::1" || h === "0.0.0.0") {
    return true;
  }
  const ip = parseIpv4(h);
  return ip !== null && ip[0] === 127;
}

export function isPrivateOrMetadataHost(hostname) {
  const h = stripBrackets(hostname);
  if (!h) return true;
  if (isLoopbackHost(h)) return true;
  if (h.endsWith(".local") || h.endsWith(".internal")) return true;
  if (h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) return true;
  const ip = parseIpv4(h);
  if (!ip) return false;
  const [a, b] = ip;
  return (
    a === 10 ||
    a === 0 ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    (a === 169 && b === 254) ||
    (a === 100 && b >= 64 && b <= 127)
  );
}

export function validateRemoteHttpsUrl(rawUrl, options = {}) {
  const { requireMcpSuffix = false, requireOriginOnly = false, label = "URL" } = options;
  const errors = [];
  if (typeof rawUrl !== "string" || !rawUrl.trim()) {
    return { valid: false, errors: [`${label} must be a non-empty string.`] };
  }
  const trimmed = rawUrl.trim();
  if (/\s/.test(trimmed)) {
    return { valid: false, errors: [`${label} must not contain whitespace.`] };
  }
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return { valid: false, errors: [`${label} is not a valid URL: ${trimmed}`] };
  }
  if (parsed.protocol !== "https:") {
    errors.push(`${label} must use strict https:// scheme (got ${parsed.protocol}).`);
  }
  if (parsed.username || parsed.password) {
    errors.push(`${label} must not embed userinfo credentials.`);
  }
  if (parsed.search || parsed.hash) {
    errors.push(`${label} must not include query parameters or fragments.`);
  }
  if (!parsed.hostname || PLACEHOLDER_PATTERN.test(parsed.hostname)) {
    errors.push(`${label} hostname must be a real non-placeholder domain.`);
  }
  if (isLoopbackHost(parsed.hostname)) {
    errors.push(`${label} must not target a loopback host (${parsed.hostname}).`);
  } else if (isPrivateOrMetadataHost(parsed.hostname)) {
    errors.push(`${label} must not target a private or metadata host (${parsed.hostname}).`);
  }
  if (requireOriginOnly) {
    if (parsed.pathname !== "/" || trimmed.endsWith("/")) {
      errors.push(`${label} must be an origin-only URL without path or trailing slash (got ${trimmed}).`);
    }
  }
  if (requireMcpSuffix && !parsed.pathname.endsWith("/mcp")) {
    errors.push(`${label} pathname must end in /mcp (got ${parsed.pathname}).`);
  }
  return { valid: errors.length === 0, errors, parsed };
}

export function validateAccessTeamDomain(domain) {
  const errors = [];
  if (typeof domain !== "string" || !domain.trim()) {
    return { valid: false, errors: ["ZALMOXIS_ACCESS_TEAM_DOMAIN must be non-empty."] };
  }
  const trimmed = domain.trim();
  if (PLACEHOLDER_PATTERN.test(trimmed)) {
    errors.push("ZALMOXIS_ACCESS_TEAM_DOMAIN must not be a placeholder value.");
  }
  if (!/^[a-z0-9-]+\.cloudflareaccess\.com$/i.test(trimmed)) {
    errors.push(
      `ZALMOXIS_ACCESS_TEAM_DOMAIN must match <team>.cloudflareaccess.com without scheme or path (got ${trimmed}).`
    );
  }
  return { valid: errors.length === 0, errors };
}

function resolveEnvField(env, primaryKey, aliasKey) {
  const primary = env[primaryKey];
  const alias = aliasKey && aliasKey !== primaryKey ? env[aliasKey] : undefined;
  const hasPrimary = typeof primary === "string" && primary.trim().length > 0;
  const hasAlias = typeof alias === "string" && alias.trim().length > 0;
  if (hasPrimary && hasAlias && primary.trim() !== alias.trim()) {
    return {
      value: "",
      conflict: `Conflicting values provided for ${primaryKey} and ${aliasKey}.`,
    };
  }
  return {
    value: hasPrimary ? primary.trim() : hasAlias ? alias.trim() : "",
    conflict: null,
  };
}

export function validateDeploymentEnv(env = {}) {
  const errors = [];
  const normalized = {};

  for (const spec of REQUIRED_SECRETS_AND_VARS) {
    const { value, conflict } = resolveEnvField(env, spec.key, spec.envAlias);
    if (conflict) {
      errors.push(conflict);
      continue;
    }
    if (!value) {
      errors.push(`Missing required deployment secret/variable: ${spec.key} (or ${spec.envAlias}).`);
      continue;
    }
    if (PLACEHOLDER_PATTERN.test(value)) {
      errors.push(`${spec.key} contains a placeholder value.`);
    }
    normalized[spec.key] = value;
  }

  if (normalized.ZALMOXIS_AUTH_URL) {
    const authRes = validateRemoteHttpsUrl(normalized.ZALMOXIS_AUTH_URL, {
      requireOriginOnly: true,
      label: "ZALMOXIS_AUTH_URL",
    });
    errors.push(...authRes.errors);
  }
  if (normalized.ZALMOXIS_MCP_URL) {
    const mcpRes = validateRemoteHttpsUrl(normalized.ZALMOXIS_MCP_URL, {
      requireMcpSuffix: true,
      label: "ZALMOXIS_MCP_URL",
    });
    errors.push(...mcpRes.errors);
  }
  if (normalized.ZALMOXIS_AUTH_URL && normalized.ZALMOXIS_MCP_URL) {
    if (normalized.ZALMOXIS_AUTH_URL === normalized.ZALMOXIS_MCP_URL) {
      errors.push("ZALMOXIS_AUTH_URL and ZALMOXIS_MCP_URL must be distinct resource endpoints.");
    }
  }
  if (normalized.ZALMOXIS_ACCESS_TEAM_DOMAIN) {
    const domainRes = validateAccessTeamDomain(normalized.ZALMOXIS_ACCESS_TEAM_DOMAIN);
    errors.push(...domainRes.errors);
  }
  if (normalized.ZALMOXIS_ACCESS_AUD && normalized.ZALMOXIS_ACCESS_AUD.length < 16) {
    errors.push("ZALMOXIS_ACCESS_AUD looks too short to be a valid Cloudflare Access audience tag.");
  }
  for (const idKey of ["ZALMOXIS_OAUTH_KV_ID", "ZALMOXIS_BRIDGE_D1_ID"]) {
    const val = normalized[idKey];
    if (val && !/^[a-f0-9-]{16,64}$/i.test(val)) {
      errors.push(`${idKey} must be a 16-64 character hex/UUID resource identifier (got ${val}).`);
    }
  }

  return {
    valid: errors.length === 0,
    errors,
    normalized,
  };
}

export function validateWorkflowText(workflowText) {
  const errors = [];
  if (typeof workflowText !== "string" || !workflowText.trim()) {
    return { valid: false, errors: ["Workflow file .github/workflows/bridge-deploy.yml is empty or missing."] };
  }

  if (!/^\s*workflow_dispatch\s*:/m.test(workflowText)) {
    errors.push("Workflow must be triggered via manual workflow_dispatch.");
  }
  if (/^\s*(push|pull_request)\s*:/m.test(workflowText)) {
    errors.push("Workflow must not deploy automatically on push or pull_request.");
  }
  if (!/github\.event\.inputs\.confirmation\s*==\s*['"]DEPLOY['"]/.test(workflowText)) {
    errors.push("Workflow job must require github.event.inputs.confirmation == 'DEPLOY'.");
  }
  if (!/environment:\s*zalmoxis-bridge\b/.test(workflowText)) {
    errors.push("Workflow must target environment zalmoxis-bridge.");
  }

  for (const spec of REQUIRED_SECRETS_AND_VARS) {
    if (!workflowText.includes(spec.workflowRef)) {
      errors.push(`Workflow must map ${spec.workflowRef}.`);
    }
    if (!new RegExp(`\\b${spec.envAlias}\\b`).test(workflowText)) {
      errors.push(`Workflow must enforce non-empty check for ${spec.envAlias}.`);
    }
  }

  if (!workflowText.includes('"$AUTH_URL" != https://* || "$MCP_URL" != https://*/mcp')) {
    errors.push("Workflow must enforce strict HTTPS AUTH_URL and https://*/mcp MCP_URL validation.");
  }

  if (!/working-directory:\s*bridge\/auth-server[\s\S]*npm run typecheck/.test(workflowText)) {
    errors.push("Workflow must run npm run typecheck in bridge/auth-server.");
  }
  if (!/working-directory:\s*bridge\/mcp-server[\s\S]*npm run typecheck[\s\S]*npm test/.test(workflowText)) {
    errors.push("Workflow must run npm run typecheck and npm test in bridge/mcp-server.");
  }

  const authDeployIdx = workflowText.indexOf("Deploy OAuth authorization service");
  const mcpDeployIdx = workflowText.indexOf("Deploy OAuth-protected MCP server");
  if (authDeployIdx === -1 || mcpDeployIdx === -1 || authDeployIdx > mcpDeployIdx) {
    errors.push("Workflow must deploy OAuth authorization service before MCP server.");
  }

  const migrationGuards = [
    { file: "0001_init.sql", guard: /sqlite_master[\s\S]*name='bridges'[\s\S]*0001_init\.sql/ },
    { file: "0002_oauth_pairing.sql", guard: /PRAGMA table_info\(bridges\)[\s\S]*"owner_id"[\s\S]*0002_oauth_pairing\.sql/ },
    { file: "0003_client_isolation.sql", guard: /PRAGMA table_info\(bridges\)[\s\S]*"client_id"[\s\S]*0003_client_isolation\.sql/ },
  ];
  for (const { file, guard } of migrationGuards) {
    if (!guard.test(workflowText)) {
      errors.push(`Workflow must idempotently guard D1 migration ${file} before executing.`);
    }
  }

  return { valid: errors.length === 0, errors };
}

function validatePackageJsonCommon(pkg, expectedName, requiredScripts, requiredDeps, requiredDevDeps) {
  const errors = [];
  if (!pkg || typeof pkg !== "object") {
    return { valid: false, errors: [`${expectedName} package.json must be a JSON object.`] };
  }
  if (pkg.name !== expectedName) {
    errors.push(`Expected package name '${expectedName}', got '${pkg.name}'.`);
  }
  if (pkg.private !== true) {
    errors.push(`${expectedName} package.json must set "private": true.`);
  }
  if (pkg.type !== "module") {
    errors.push(`${expectedName} package.json must set "type": "module".`);
  }
  for (const script of requiredScripts) {
    if (!pkg.scripts || typeof pkg.scripts[script] !== "string" || !pkg.scripts[script].trim()) {
      errors.push(`${expectedName} package.json missing required script '${script}'.`);
    }
  }
  for (const dep of requiredDeps) {
    if (!pkg.dependencies || typeof pkg.dependencies[dep] !== "string") {
      errors.push(`${expectedName} package.json missing required dependency '${dep}'.`);
    }
  }
  for (const dep of requiredDevDeps) {
    if (!pkg.devDependencies || typeof pkg.devDependencies[dep] !== "string") {
      errors.push(`${expectedName} package.json missing required devDependency '${dep}'.`);
    }
  }
  return { valid: errors.length === 0, errors };
}

export function validateAuthPackageJson(pkg) {
  const res = validatePackageJsonCommon(
    pkg,
    "zalmoxis-bridge-auth",
    ["dev", "deploy", "typecheck"],
    ["@cloudflare/workers-oauth-provider", "jose"],
    ["typescript", "wrangler", "@cloudflare/workers-types"]
  );
  if (pkg?.scripts?.typecheck && !pkg.scripts.typecheck.includes("tsc")) {
    res.errors.push("zalmoxis-bridge-auth typecheck script must invoke tsc.");
    res.valid = false;
  }
  return res;
}

export function validateMcpPackageJson(pkg) {
  const res = validatePackageJsonCommon(
    pkg,
    "zalmoxis-mcp-server",
    ["dev", "deploy", "typecheck", "test"],
    ["@cloudflare/workers-oauth-provider", "@modelcontextprotocol/server", "agents", "zod"],
    ["typescript", "wrangler", "@cloudflare/workers-types"]
  );
  if (pkg?.scripts?.typecheck && !pkg.scripts.typecheck.includes("tsc")) {
    res.errors.push("zalmoxis-mcp-server typecheck script must invoke tsc.");
    res.valid = false;
  }
  if (pkg?.scripts?.test && !pkg.scripts.test.includes("node")) {
    res.errors.push("zalmoxis-mcp-server test script must execute node test runner.");
    res.valid = false;
  }
  return res;
}

function stripSqlComments(sql) {
  return sql
    .replace(/--[^\n\r]*/g, "")
    .replace(/\/\*[\s\S]*?\*\//g, "");
}

function splitTopLevelComma(body) {
  const items = [];
  let depth = 0;
  let current = "";
  let quote = null;
  for (let i = 0; i < body.length; i += 1) {
    const ch = body[i];
    if (quote) {
      current += ch;
      if (ch === quote && body[i - 1] !== "\\") quote = null;
      continue;
    }
    if (ch === "'" || ch === '"') {
      quote = ch;
      current += ch;
      continue;
    }
    if (ch === "(") depth += 1;
    else if (ch === ")") depth = Math.max(0, depth - 1);
    if (ch === "," && depth === 0) {
      if (current.trim()) items.push(current.trim());
      current = "";
    } else {
      current += ch;
    }
  }
  if (current.trim()) items.push(current.trim());
  return items;
}

function parseSqlStatements(sql) {
  return stripSqlComments(sql)
    .split(";")
    .map((s) => s.trim())
    .filter(Boolean);
}

export function validateMigrations(migrations, workflowText = "") {
  const errors = [];
  const { initSql, oauthPairingSql, clientIsolationSql } = migrations || {};
  const ordered = [
    { name: "0001_init.sql", sql: initSql, guardColumn: null, tableCheck: "bridges" },
    { name: "0002_oauth_pairing.sql", sql: oauthPairingSql, guardColumn: "owner_id", tableCheck: null },
    { name: "0003_client_isolation.sql", sql: clientIsolationSql, guardColumn: "client_id", tableCheck: null },
  ];

  const tables = new Map();
  const indexes = new Map();

  for (const item of ordered) {
    if (typeof item.sql !== "string" || !item.sql.trim()) {
      errors.push(`Migration ${item.name} is missing or empty.`);
      continue;
    }
    const statements = parseSqlStatements(item.sql);
    if (statements.length === 0) {
      errors.push(`Migration ${item.name} contains no SQL statements.`);
      continue;
    }

    for (const stmt of statements) {
      const createTableMatch = stmt.match(
        /^CREATE\s+TABLE\s+(?:(IF\s+NOT\s+EXISTS)\s+)?([a-z_][a-z0-9_]*)\s*\(([\s\S]+)\)$/i
      );
      if (createTableMatch) {
        const hasIfNotExists = Boolean(createTableMatch[1]);
        const tableName = createTableMatch[2].toLowerCase();
        const body = createTableMatch[3];
        if (!hasIfNotExists) {
          errors.push(`Migration ${item.name} table '${tableName}' must use CREATE TABLE IF NOT EXISTS for idempotency.`);
        }
        const cols = tables.get(tableName) ?? new Set();
        for (const def of splitTopLevelComma(body)) {
          if (/^(PRIMARY\s+KEY|FOREIGN\s+KEY|UNIQUE|CHECK|CONSTRAINT)\b/i.test(def)) continue;
          const colMatch = def.match(/^([a-z_][a-z0-9_]*)\b/i);
          if (colMatch) cols.add(colMatch[1].toLowerCase());
        }
        tables.set(tableName, cols);
        continue;
      }

      const createIndexMatch = stmt.match(
        /^CREATE\s+(?:UNIQUE\s+)?INDEX\s+(?:(IF\s+NOT\s+EXISTS)\s+)?([a-z_][a-z0-9_]*)\s+ON\s+([a-z_][a-z0-9_]*)\s*\(([^)]+)\)$/i
      );
      if (createIndexMatch) {
        const hasIfNotExists = Boolean(createIndexMatch[1]);
        const idxName = createIndexMatch[2].toLowerCase();
        const tableName = createIndexMatch[3].toLowerCase();
        const idxCols = createIndexMatch[4]
          .split(",")
          .map((c) => c.trim().toLowerCase())
          .filter(Boolean);
        if (!hasIfNotExists) {
          errors.push(`Migration ${item.name} index '${idxName}' must use CREATE INDEX IF NOT EXISTS for idempotency.`);
        }
        if (!tables.has(tableName)) {
          errors.push(`Migration ${item.name} index '${idxName}' references unknown table '${tableName}'.`);
        }
        indexes.set(idxName, { table: tableName, columns: idxCols });
        continue;
      }

      const alterMatch = stmt.match(
        /^ALTER\s+TABLE\s+([a-z_][a-z0-9_]*)\s+ADD\s+COLUMN\s+([a-z_][a-z0-9_]*)\b/i
      );
      if (alterMatch) {
        const tableName = alterMatch[1].toLowerCase();
        const colName = alterMatch[2].toLowerCase();
        if (!tables.has(tableName)) {
          errors.push(`Migration ${item.name} alters unknown table '${tableName}'.`);
        } else {
          const cols = tables.get(tableName);
          if (cols.has(colName)) {
            errors.push(`Migration ${item.name} duplicates column '${colName}' on '${tableName}'.`);
          }
          cols.add(colName);
        }
        if (workflowText) {
          const guardedInWorkflow =
            workflowText.includes(`PRAGMA table_info(${tableName})`) &&
            workflowText.includes(`"${colName}"`) &&
            workflowText.includes(item.name);
          if (!guardedInWorkflow) {
            errors.push(
              `Non-idempotent ALTER TABLE in ${item.name} (${tableName}.${colName}) must be guarded in workflow via PRAGMA table_info(${tableName}).`
            );
          }
        }
        continue;
      }

      errors.push(`Migration ${item.name} contains unsupported or unguarded statement: ${stmt.slice(0, 60)}`);
    }
  }

  const requiredTables = {
    bridges: [
      "id",
      "provider",
      "pair_hash",
      "pair_expires",
      "device_token_hash",
      "provider_token_hash",
      "created",
      "revoked",
      "owner_id",
      "client_id",
    ],
    messages: ["id", "bridge_id", "direction", "body", "created", "expires", "status", "reply"],
    pairing_attempts: ["actor", "attempted_at"],
  };

  for (const [tableName, reqCols] of Object.entries(requiredTables)) {
    const actualCols = tables.get(tableName);
    if (!actualCols) {
      errors.push(`Missing required D1 table '${tableName}' across migrations.`);
      continue;
    }
    for (const col of reqCols) {
      if (!actualCols.has(col)) {
        errors.push(`Missing required column '${tableName}.${col}' across migrations.`);
      }
    }
  }

  if (!indexes.has("idx_bridge_pair")) errors.push("Missing index 'idx_bridge_pair'.");
  if (!indexes.has("idx_bridge_messages")) errors.push("Missing index 'idx_bridge_messages'.");
  if (!indexes.has("idx_bridges_owner")) errors.push("Missing index 'idx_bridges_owner'.");
  if (!indexes.has("idx_pairing_attempts")) errors.push("Missing index 'idx_pairing_attempts'.");
  const clientIdx = indexes.get("idx_bridges_oauth_client");
  if (!clientIdx || !clientIdx.columns.includes("owner_id") || !clientIdx.columns.includes("client_id")) {
    errors.push("Missing or incomplete index 'idx_bridges_oauth_client' on (owner_id, client_id, ...).");
  }

  return {
    valid: errors.length === 0,
    errors,
    tables: Object.fromEntries([...tables.entries()].map(([k, v]) => [k, [...v]])),
    indexes: Object.fromEntries(indexes.entries()),
  };
}

export function generateWranglerConfigs(deployEnv) {
  const { valid, errors, normalized } = validateDeploymentEnv(deployEnv);
  if (!valid) {
    throw new Error(`Invalid deployment environment: ${errors.join(" ")}`);
  }
  const base = { compatibility_date: "2026-11-23", compatibility_flags: ["nodejs_compat"] };
  const auth = {
    ...base,
    name: "zalmoxis-auth",
    main: "src/index.ts",
    compatibility_flags: ["nodejs_compat", "global_fetch_strictly_public"],
    vars: {
      ISSUER: normalized.ZALMOXIS_AUTH_URL,
      MCP_SERVER_URL: normalized.ZALMOXIS_MCP_URL,
      ACCESS_TEAM_DOMAIN: normalized.ZALMOXIS_ACCESS_TEAM_DOMAIN,
      ACCESS_AUD: normalized.ZALMOXIS_ACCESS_AUD,
    },
    kv_namespaces: [{ binding: "OAUTH_KV", id: normalized.ZALMOXIS_OAUTH_KV_ID }],
  };
  const mcp = {
    ...base,
    name: "zalmoxis-mcp",
    main: "src/index.ts",
    vars: {
      MCP_SERVER_URL: normalized.ZALMOXIS_MCP_URL,
      AUTH_SERVER_URL: normalized.ZALMOXIS_AUTH_URL,
    },
    d1_databases: [
      {
        binding: "DB",
        database_name: "zalmoxis-bridge",
        database_id: normalized.ZALMOXIS_BRIDGE_D1_ID,
      },
    ],
    services: [{ binding: "AUTH_SERVER", service: "zalmoxis-auth" }],
    triggers: { crons: ["0 4 * * *"] },
  };
  return { auth, mcp };
}

function checkNoForbiddenSecretsInVars(vars, workerLabel, errors) {
  if (!vars || typeof vars !== "object") return;
  for (const key of Object.keys(vars)) {
    if (FORBIDDEN_SECRET_VAR_NAMES.has(key.toUpperCase()) || /API_KEY|SECRET|TOKEN/i.test(key)) {
      errors.push(`${workerLabel}.vars must not contain secret/API-key field '${key}'.`);
    }
  }
}

export function validateWranglerConfigs(configs) {
  const errors = [];
  const { auth, mcp } = configs || {};

  if (!auth || typeof auth !== "object") {
    errors.push("Missing auth Wrangler configuration.");
  } else {
    if (auth.name !== "zalmoxis-auth") errors.push(`auth.name must be 'zalmoxis-auth' (got ${auth.name}).`);
    if (auth.main !== "src/index.ts") errors.push(`auth.main must be 'src/index.ts' (got ${auth.main}).`);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(String(auth.compatibility_date || ""))) {
      errors.push("auth.compatibility_date must be YYYY-MM-DD.");
    }
    const flags = Array.isArray(auth.compatibility_flags) ? auth.compatibility_flags : [];
    if (!flags.includes("nodejs_compat")) errors.push("auth.compatibility_flags must include 'nodejs_compat'.");
    if (!flags.includes("global_fetch_strictly_public")) {
      errors.push("auth.compatibility_flags must include 'global_fetch_strictly_public'.");
    }
    checkNoForbiddenSecretsInVars(auth.vars, "auth", errors);
    const issuerRes = validateRemoteHttpsUrl(auth.vars?.ISSUER, { requireOriginOnly: true, label: "auth.vars.ISSUER" });
    errors.push(...issuerRes.errors);
    const mcpRes = validateRemoteHttpsUrl(auth.vars?.MCP_SERVER_URL, { requireMcpSuffix: true, label: "auth.vars.MCP_SERVER_URL" });
    errors.push(...mcpRes.errors);
    const teamRes = validateAccessTeamDomain(auth.vars?.ACCESS_TEAM_DOMAIN);
    errors.push(...teamRes.errors);
    if (!auth.vars?.ACCESS_AUD || PLACEHOLDER_PATTERN.test(String(auth.vars.ACCESS_AUD))) {
      errors.push("auth.vars.ACCESS_AUD must be non-empty and non-placeholder.");
    }
    const kv = Array.isArray(auth.kv_namespaces) ? auth.kv_namespaces.find((k) => k.binding === "OAUTH_KV") : null;
    if (!kv || !kv.id || PLACEHOLDER_PATTERN.test(String(kv.id))) {
      errors.push("auth.kv_namespaces must bind 'OAUTH_KV' to a non-placeholder namespace ID.");
    }
    if (Array.isArray(auth.d1_databases) && auth.d1_databases.length > 0) {
      errors.push("auth worker must not bind D1 bridge message database directly.");
    }
  }

  if (!mcp || typeof mcp !== "object") {
    errors.push("Missing mcp Wrangler configuration.");
  } else {
    if (mcp.name !== "zalmoxis-mcp") errors.push(`mcp.name must be 'zalmoxis-mcp' (got ${mcp.name}).`);
    if (mcp.main !== "src/index.ts") errors.push(`mcp.main must be 'src/index.ts' (got ${mcp.main}).`);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(String(mcp.compatibility_date || ""))) {
      errors.push("mcp.compatibility_date must be YYYY-MM-DD.");
    }
    const flags = Array.isArray(mcp.compatibility_flags) ? mcp.compatibility_flags : [];
    if (!flags.includes("nodejs_compat")) errors.push("mcp.compatibility_flags must include 'nodejs_compat'.");
    checkNoForbiddenSecretsInVars(mcp.vars, "mcp", errors);
    const mcpUrlRes = validateRemoteHttpsUrl(mcp.vars?.MCP_SERVER_URL, {
      requireMcpSuffix: true,
      label: "mcp.vars.MCP_SERVER_URL",
    });
    errors.push(...mcpUrlRes.errors);
    const authUrlRes = validateRemoteHttpsUrl(mcp.vars?.AUTH_SERVER_URL, {
      requireOriginOnly: true,
      label: "mcp.vars.AUTH_SERVER_URL",
    });
    errors.push(...authUrlRes.errors);

    const d1 = Array.isArray(mcp.d1_databases) ? mcp.d1_databases.find((d) => d.binding === "DB") : null;
    if (!d1 || d1.database_name !== "zalmoxis-bridge" || !d1.database_id || PLACEHOLDER_PATTERN.test(String(d1.database_id))) {
      errors.push("mcp.d1_databases must bind 'DB' to database_name 'zalmoxis-bridge' with a non-placeholder database_id.");
    }
    const authSvc = Array.isArray(mcp.services) ? mcp.services.find((s) => s.binding === "AUTH_SERVER") : null;
    if (!authSvc || authSvc.service !== auth?.name) {
      errors.push(`mcp.services must bind 'AUTH_SERVER' to service '${auth?.name || "zalmoxis-auth"}'.`);
    }
    const crons = mcp.triggers?.crons;
    if (!Array.isArray(crons) || crons.length === 0 || crons.some((c) => String(c).trim().split(/\s+/).length !== 5)) {
      errors.push("mcp.triggers.crons must contain at least one valid 5-field cron schedule.");
    }
  }

  if (auth?.vars && mcp?.vars) {
    if (auth.vars.ISSUER !== mcp.vars.AUTH_SERVER_URL) {
      errors.push("OAuth metadata mismatch: auth.vars.ISSUER must equal mcp.vars.AUTH_SERVER_URL.");
    }
    if (auth.vars.MCP_SERVER_URL !== mcp.vars.MCP_SERVER_URL) {
      errors.push("OAuth metadata mismatch: auth.vars.MCP_SERVER_URL must equal mcp.vars.MCP_SERVER_URL.");
    }
  }

  return { valid: errors.length === 0, errors };
}

export function validateExampleWranglerConfigs(authExample, mcpExample) {
  const errors = [];
  if (!authExample || authExample.name !== "zalmoxis-auth" || authExample.main !== "src/index.ts") {
    errors.push("bridge/auth-server/wrangler.example.jsonc structure mismatch.");
  }
  if (!Array.isArray(authExample?.kv_namespaces) || authExample.kv_namespaces[0]?.binding !== "OAUTH_KV") {
    errors.push("bridge/auth-server/wrangler.example.jsonc missing OAUTH_KV binding.");
  }
  if (!mcpExample || mcpExample.name !== "zalmoxis-mcp" || mcpExample.main !== "src/index.ts") {
    errors.push("bridge/mcp-server/wrangler.example.jsonc structure mismatch.");
  }
  if (!Array.isArray(mcpExample?.d1_databases) || mcpExample.d1_databases[0]?.binding !== "DB") {
    errors.push("bridge/mcp-server/wrangler.example.jsonc missing DB binding.");
  }
  if (!Array.isArray(mcpExample?.services) || mcpExample.services[0]?.binding !== "AUTH_SERVER") {
    errors.push("bridge/mcp-server/wrangler.example.jsonc missing AUTH_SERVER service binding.");
  }
  return { valid: errors.length === 0, errors };
}

export function validateOAuthResourceMetadataSource(authIndexTs, mcpIndexTs) {
  const errors = [];
  if (!/new OAuthAuthorizationServer[\s\S]*issuer:\s*\(env as Env\)\.ISSUER[\s\S]*resources:\s*\[\(env as Env\)\.MCP_SERVER_URL\]/.test(authIndexTs)) {
    errors.push("bridge/auth-server/src/index.ts must bind OAuthAuthorizationServer issuer=ISSUER and resources=[MCP_SERVER_URL].");
  }
  if (!/cf-access-jwt-assertion/.test(authIndexTs) || !/algorithms:\s*\["RS256"\]/.test(authIndexTs)) {
    errors.push("bridge/auth-server/src/index.ts must verify Cloudflare Access RS256 JWT assertion.");
  }
  if (!/origin !== e\.ISSUER/.test(authIndexTs)) {
    errors.push("bridge/auth-server/src/index.ts must enforce exact origin === e.ISSUER check on consent POST.");
  }
  if (!/new OAuthResourceServer[\s\S]*resource:\s*env\.MCP_SERVER_URL[\s\S]*authorization_servers:\s*\[env\.AUTH_SERVER_URL\]/.test(mcpIndexTs)) {
    errors.push("bridge/mcp-server/src/index.ts must publish OAuth resourceMetadata binding MCP_SERVER_URL and AUTH_SERVER_URL.");
  }
  if (!/requiredScopes:\s*\["mcp:read"\]/.test(mcpIndexTs) || !/e\.AUTH_SERVER\.validateToken/.test(mcpIndexTs)) {
    errors.push("bridge/mcp-server/src/index.ts must require mcp:read and delegate token validation to AUTH_SERVER service binding.");
  }
  return { valid: errors.length === 0, errors };
}

export function buildSmokeDeployEnv() {
  return {
    CLOUDFLARE_API_TOKEN: "local-smoke-nonsecret-cf-api-token-placeholder",
    CLOUDFLARE_ACCOUNT_ID: "0123456789abcdef0123456789abcdef",
    ZALMOXIS_AUTH_URL: "https://zalmoxis-auth-smoke.workers.dev",
    ZALMOXIS_MCP_URL: "https://zalmoxis-mcp-smoke.workers.dev/mcp",
    ZALMOXIS_ACCESS_TEAM_DOMAIN: "zalmoxis-smoke.cloudflareaccess.com",
    ZALMOXIS_ACCESS_AUD: "smoke-aud-0123456789abcdef0123456789abcdef",
    ZALMOXIS_OAUTH_KV_ID: "0123456789abcdef0123456789abcdef",
    ZALMOXIS_BRIDGE_D1_ID: "11111111-2222-3333-4444-555555555555",
  };
}

export function validateBridgeDeploy(repoRoot = DEFAULT_REPO_ROOT) {
  const checks = [];
  const record = (name, res, extra = {}) => {
    checks.push({ name, passed: res.valid, errors: res.errors, ...extra });
  };

  const readText = (rel) => {
    const abs = path.join(repoRoot, rel);
    return existsSync(abs) ? readFileSync(abs, "utf8") : "";
  };
  const readJson = (rel) => {
    const raw = readText(rel);
    if (!raw) return null;
    try {
      return JSON.parse(raw);
    } catch {
      return null;
    }
  };

  const workflowText = readText(".github/workflows/bridge-deploy.yml");
  record("workflow:bridge-deploy.yml", validateWorkflowText(workflowText));

  record(
    "package:bridge/auth-server/package.json",
    validateAuthPackageJson(readJson("bridge/auth-server/package.json"))
  );
  record(
    "package:bridge/mcp-server/package.json",
    validateMcpPackageJson(readJson("bridge/mcp-server/package.json"))
  );

  const migrationRes = validateMigrations(
    {
      initSql: readText("bridge/migrations/0001_init.sql"),
      oauthPairingSql: readText("bridge/migrations/0002_oauth_pairing.sql"),
      clientIsolationSql: readText("bridge/migrations/0003_client_isolation.sql"),
    },
    workflowText
  );
  record("migrations:d1-schema-and-idempotency", migrationRes, {
    tables: migrationRes.tables,
  });

  record(
    "source:oauth-resource-metadata",
    validateOAuthResourceMetadataSource(
      readText("bridge/auth-server/src/index.ts"),
      readText("bridge/mcp-server/src/index.ts")
    )
  );

  record(
    "examples:wrangler.example.jsonc",
    validateExampleWranglerConfigs(
      readJson("bridge/auth-server/wrangler.example.jsonc"),
      readJson("bridge/mcp-server/wrangler.example.jsonc")
    )
  );

  const smokeEnv = buildSmokeDeployEnv();
  const smokeConfigs = generateWranglerConfigs(smokeEnv);
  const smokeRes = validateWranglerConfigs(smokeConfigs);
  record("smoke:generated-wrangler-configs", smokeRes);

  const errors = checks.flatMap((c) => c.errors.map((e) => `[${c.name}] ${e}`));
  return {
    ok: checks.every((c) => c.passed),
    checks,
    errors,
    smokeConfigs,
    tables: migrationRes.tables,
  };
}

export function formatSummary(result) {
  const lines = ["Zalmoxis Bridge Deployment & Smoke Validation Summary"];
  for (const check of result.checks) {
    lines.push(`  [${check.passed ? "PASS" : "FAIL"}] ${check.name}`);
    for (const err of check.errors) {
      lines.push(`         -> ${err}`);
    }
  }
  const passedCount = result.checks.filter((c) => c.passed).length;
  lines.push(
    `Result: ${result.ok ? "PASS" : "FAIL"} (${passedCount}/${result.checks.length} checks passed, ${result.errors.length} error(s))`
  );
  return lines.join("\n");
}

function isExecutedDirectly() {
  if (!process.argv[1]) return false;
  try {
    return import.meta.url === pathToFileURL(realpathSync(process.argv[1])).href;
  } catch {
    return false;
  }
}

if (isExecutedDirectly()) {
  const result = validateBridgeDeploy(DEFAULT_REPO_ROOT);
  console.log(formatSummary(result));
  if (!result.ok) {
    process.exitCode = 1;
  }
}
