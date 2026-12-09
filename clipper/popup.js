const LOOPBACK_HOSTS = new Set(["127.0.0.1", "localhost", "[::1]", "::1"]);

export function validateLoopbackTarget(rawUrl) {
  if (typeof rawUrl !== "string" || !rawUrl.trim()) {
    throw new Error("Target URL is required.");
  }
  const parsed = new URL(rawUrl.trim());
  if (parsed.protocol !== "http:") {
    throw new Error("Loopback target must use http:// on localhost or 127.0.0.1.");
  }
  if (parsed.username || parsed.password) {
    throw new Error("Credentials in target URL are disallowed.");
  }
  if (!LOOPBACK_HOSTS.has(parsed.hostname.toLowerCase())) {
    throw new Error(`Blocked non-loopback host: ${parsed.hostname}`);
  }
  return parsed.origin;
}

export function buildClipPayload({ url, title = "", snippet = "", notes = "" } = {}) {
  if (typeof url !== "string" || !url.trim()) {
    throw new Error("Page URL is required.");
  }
  const parsed = new URL(url.trim());
  if (parsed.protocol !== "https:") {
    throw new Error(`Only https:// pages can be clipped (got ${parsed.protocol}).`);
  }
  if (parsed.username || parsed.password) {
    throw new Error("Page URLs containing embedded credentials cannot be clipped.");
  }

  return {
    url: parsed.toString(),
    title: String(title).trim().slice(0, 300),
    snippet: String(snippet).trim().slice(0, 8000),
    notes: String(notes).trim().slice(0, 2000),
    untrusted_source: true,
    clipped_at: new Date().toISOString()
  };
}

export async function sendClip({ endpointUrl, bearerToken, page, fetchImpl = globalThis.fetch }) {
  const origin = validateLoopbackTarget(endpointUrl);
  const token = typeof bearerToken === "string" ? bearerToken.trim() : "";
  if (!token) {
    throw new Error("Bearer token is required.");
  }
  if (typeof fetchImpl !== "function") {
    throw new Error("Fetch implementation is unavailable.");
  }

  const payload = buildClipPayload(page);
  const rpcBody = {
    jsonrpc: "2.0",
    id: `clip-${Date.now()}`,
    method: "tools/call",
    params: {
      name: "clip_web_item",
      arguments: payload
    }
  };

  const response = await fetchImpl(`${origin}/mcp`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify(rpcBody)
  });

  if (!response.ok) {
    const errText = await response.text().catch(() => "");
    throw new Error(`Clip request failed (${response.status}): ${errText}`.trim());
  }
  return response.json();
}

if (typeof document !== "undefined" && typeof chrome !== "undefined" && chrome.tabs) {
  const form = document.getElementById("clip-form");
  const statusEl = document.getElementById("clip-status");
  form?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const endpointUrl = document.getElementById("endpoint")?.value ?? "";
    const bearerToken = document.getElementById("token")?.value ?? "";
    const notes = document.getElementById("notes")?.value ?? "";

    try {
      if (statusEl) statusEl.textContent = "Reading active tab…";
      const tabs = await chrome.tabs.query({ active: true, currentWindow: true });
      const activeTab = tabs[0];
      if (!activeTab?.url) {
        throw new Error("No active tab URL available.");
      }
      await sendClip({
        endpointUrl,
        bearerToken,
        page: {
          url: activeTab.url,
          title: activeTab.title ?? "",
          snippet: "",
          notes
        }
      });
      if (statusEl) statusEl.textContent = "Clipped locally via loopback MCP.";
    } catch (error) {
      if (statusEl) {
        statusEl.textContent = `Blocked: ${error instanceof Error ? error.message : String(error)}`;
      }
    }
  });
}
