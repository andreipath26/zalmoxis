# Resolved npm licensing audit — 2026-12-09

Source: GitHub Actions run 48356126132, artifact 16309964260, commit d40b2c8c3f910e3dba09e8b2162194de901c66b5.
Reviewed actual npm lock and installed package metadata inventory (not only package.json).

| Tree | Entries | Missing license metadata |
|---|---:|---:|
| auth-server | 141 | 53 |
| mcp-server | 322 | 68 |

Entries include duplicated dependencies and platform-conditional lock entries.
Missing metadata does not establish that a package is unlicensed. Inspect exact
package archive and resolved deployment bundle before clearance.

Notable obligations:
- @img/sharp-libvips-linux-x64 1.3.4: LGPL-3.0-or-later, development dependency in both trees.
- @img/sharp-wasm32 0.35.5: Apache-2.0 AND LGPL-3.0-or-later AND MIT, development dependency.
- caniuse-lite 1.0.30001832: CC-BY-4.0, non-development in MCP tree. Preserve applicable attribution if redistributed.
- Cloudflare tools: MIT OR Apache-2.0 declarations; document selected applicable route and retain notices.
- Optional esbuild, workerd, sharp, rolldown and fsevents entries lack retrieved license metadata in this inventory.

Do not infer distribution from npm dev flag alone. Inspect deployed Worker bundle
and any packaged build tools. Do not remove required LGPL components merely
because they are reciprocal; assess actual distribution and applicable obligations.
No production dependency or source ownership clearance is granted by this report.
