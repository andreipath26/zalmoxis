/**
 * Track 2 (Part 3): Edge Bridge Federated Aggregation Helper (Cloudflare Worker compatible).
 * Validates L2 norm bounds on DP-noised weight deltas and computes FedAvg checkpoints.
 */

export function l2Norm(vec) {
  let sumSq = 0;
  for (const v of vec) {
    const num = Number(v);
    if (!Number.isFinite(num)) {
      throw new Error("Non-finite value in delta vector.");
    }
    sumSq += num * num;
  }
  return Math.sqrt(sumSq);
}

export function validateAndAggregateDeltas(deltas, maxL2Norm = 1.5) {
  if (!Array.isArray(deltas) || deltas.length === 0) {
    throw new Error("At least one delta vector is required.");
  }
  const dim = deltas[0].length;
  const sum = new Array(dim).fill(0);
  for (const d of deltas) {
    if (!Array.isArray(d) || d.length !== dim) {
      throw new Error("Inconsistent delta vector dimensions.");
    }
    const norm = l2Norm(d);
    if (norm > maxL2Norm) {
      throw new Error(`Delta L2 norm ${norm.toFixed(4)} exceeds max bound ${maxL2Norm}.`);
    }
    for (let i = 0; i < dim; i++) sum[i] += Number(d[i]);
  }
  return sum.map((v) => v / deltas.length);
}
