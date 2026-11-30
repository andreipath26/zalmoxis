/**
 * MCP Server-Sent Events (SSE) Live Streaming Transport
 * Implements MCP 2024-11-05 / 2025 standard SSE streaming for real-time tool notifications and response streaming.
 */

export function formatSseEvent(event, data, id = null) {
  let frame = `event: ${event}\n`;
  if (id !== null) {
    frame += `id: ${id}\n`;
  }
  const payload = typeof data === "string" ? data : JSON.stringify(data);
  frame += `data: ${payload}\n\n`;
  return frame;
}

export function parseSseMessage(rawChunk) {
  const lines = rawChunk.split("\n");
  let event = "message";
  let id = null;
  const dataLines = [];

  for (const line of lines) {
    if (line.startsWith("event: ")) {
      event = line.substring(7).trim();
    } else if (line.startsWith("id: ")) {
      id = line.substring(4).trim();
    } else if (line.startsWith("data: ")) {
      dataLines.push(line.substring(6));
    }
  }

  if (dataLines.length === 0) return null;

  const dataStr = dataLines.join("\n");
  let parsedData;
  try {
    parsedData = JSON.parse(dataStr);
  } catch {
    parsedData = dataStr;
  }

  return { event, id, data: parsedData };
}

export class McpSseSession {
  constructor(sessionId, endpointBase = "/mcp/messages") {
    this.sessionId = sessionId;
    this.endpointUrl = `${endpointBase}?sessionId=${encodeURIComponent(sessionId)}`;
    this.messageId = 0;
  }

  getEndpointEvent() {
    return formatSseEvent("endpoint", this.endpointUrl);
  }

  formatMessage(rpcPayload) {
    this.messageId += 1;
    return formatSseEvent("message", rpcPayload, this.messageId.toString());
  }

  formatPing() {
    return formatSseEvent("ping", { timestamp: Date.now() });
  }
}
