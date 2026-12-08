import test from "node:test";
import assert from "node:assert/strict";
import { normalizeChannelEnvelope, TealkitHeadlessQueue } from "../../src/tealkit_headless.mjs";

test("Tealkit normalizes supported channels as outbound-only", () => {
  const env = normalizeChannelEnvelope({
    channel: "android_chat",
    senderId: "pixel-9",
    payload: "Summarize today",
    e2ee: true,
  });
  assert.equal(env.channel, "android_chat");
  assert.equal(env.outboundOnly, true);
  assert.equal(env.e2ee, true);

  assert.throws(() =>
    normalizeChannelEnvelope({ channel: "unknown", senderId: "x", payload: "hi" })
  );
});

test("TealkitHeadlessQueue enqueues, polls, and acknowledges durable messages", () => {
  const q = new TealkitHeadlessQueue();
  const item = q.enqueueOutbound(
    normalizeChannelEnvelope({
      channel: "mcp_sse",
      senderId: "desktop-kiln",
      payload: "Plan refactor",
    })
  );
  assert.equal(q.pollPending().length, 1);
  assert.equal(q.acknowledge(item.id), true);
  assert.equal(q.pollPending().length, 0);
});
