/**
 * Phase 4: Tealkit Headless Server Mode & Channel-Agnostic Interface
 * Outbound-only queue + normalized channel envelopes (android_chat, mcp_sse, cli, webhook).
 */

export const SUPPORTED_CHANNELS = new Set([
  "android_chat",
  "mcp_sse",
  "cli",
  "webhook",
]);

export function normalizeChannelEnvelope({
  channel,
  senderId,
  payload,
  e2ee = false,
  timestampMs = Date.now(),
}) {
  if (!SUPPORTED_CHANNELS.has(channel)) {
    throw new Error(`Unsupported channel: ${channel}`);
  }
  if (!senderId || typeof senderId !== "string") {
    throw new Error("senderId is required");
  }
  if (typeof payload !== "string" || payload.trim().length === 0) {
    throw new Error("payload must be a non-empty string");
  }
  return {
    channel,
    senderId: senderId.trim(),
    payload: payload.trim(),
    e2ee: Boolean(e2ee),
    timestampMs,
    outboundOnly: true,
  };
}

export class TealkitHeadlessQueue {
  constructor({ maxPending = 100 } = {}) {
    this.maxPending = maxPending;
    this.queue = [];
    this.deliveredIds = new Set();
  }

  enqueueOutbound(envelope) {
    if (this.queue.length >= this.maxPending) {
      throw new Error("Tealkit outbound queue capacity reached");
    }
    const id = `tk-${this.queue.length + 1}-${envelope.timestampMs}`;
    const item = { id, ...envelope, status: "queued" };
    this.queue.push(item);
    return item;
  }

  pollPending(limit = 10) {
    return this.queue.filter((item) => item.status === "queued").slice(0, limit);
  }

  acknowledge(id) {
    const item = this.queue.find((q) => q.id === id);
    if (!item) return false;
    item.status = "delivered";
    this.deliveredIds.add(id);
    return true;
  }
}
