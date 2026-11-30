import test from "node:test";
import assert from "node:assert/strict";
import { formatSseEvent, parseSseMessage, McpSseSession } from "../../src/sse_transport.mjs";

test("MCP SSE transport formats and parses standard event frames", () => {
  const frame = formatSseEvent("endpoint", "/mcp/messages?sessionId=test-123", "1");
  assert.match(frame, /^event: endpoint\n/);
  assert.match(frame, /id: 1\n/);
  assert.match(frame, /data: \/mcp\/messages\?sessionId=test-123\n\n$/);

  const parsed = parseSseMessage(frame);
  assert.equal(parsed.event, "endpoint");
  assert.equal(parsed.id, "1");
  assert.equal(parsed.data, "/mcp/messages?sessionId=test-123");
});

test("MCP SSE session generates valid handshake and streaming RPC frames", () => {
  const session = new McpSseSession("session-456");
  const handshake = session.getEndpointEvent();
  assert.equal(handshake, "event: endpoint\ndata: /mcp/messages?sessionId=session-456\n\n");

  const rpcResponse = { jsonrpc: "2.0", id: 10, result: { tool: "calendar", status: "completed" } };
  const rpcFrame = session.formatMessage(rpcResponse);
  const parsedRpc = parseSseMessage(rpcFrame);
  assert.equal(parsedRpc.event, "message");
  assert.equal(parsedRpc.id, "1");
  assert.deepEqual(parsedRpc.data, rpcResponse);
});
