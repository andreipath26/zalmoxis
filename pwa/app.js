import { evalSafeArithmetic } from "./math_eval.mjs";

const LOOPBACK_HOSTS = new Set(["127.0.0.1", "localhost", "[::1]", "::1"]);

export function isAllowedLocalUrl(rawUrl) {
  try {
    const parsed = new URL(rawUrl);
    return parsed.protocol === "http:" && LOOPBACK_HOSTS.has(parsed.hostname.toLowerCase());
  } catch {
    return false;
  }
}

export function renderHistoryEntry(container, expression, resultText, isError = false) {
  const item = document.createElement("li");
  item.textContent = `${expression} = ${resultText}`;
  if (isError) {
    item.className = "error";
  }
  container.prepend(item);
}

if (typeof window !== "undefined" && typeof document !== "undefined") {
  const swStatus = document.getElementById("sw-status");
  if ("serviceWorker" in navigator) {
    navigator.serviceWorker
      .register("./sw.js")
      .then(() => {
        if (swStatus) {
          swStatus.textContent = "Service worker active (offline shell cached).";
        }
      })
      .catch((err) => {
        if (swStatus) {
          swStatus.textContent = `Service worker unavailable: ${err.message}`;
        }
      });
  } else if (swStatus) {
    swStatus.textContent = "Service worker not supported in this browser.";
  }

  const calcForm = document.getElementById("calc-form");
  const calcInput = document.getElementById("calc-input");
  const calcOutput = document.getElementById("calc-output");
  const calcHistory = document.getElementById("calc-history");

  calcForm?.addEventListener("submit", (event) => {
    event.preventDefault();
    const expr = calcInput?.value ?? "";
    try {
      const value = evalSafeArithmetic(expr);
      const resultText = String(value);
      if (calcOutput) {
        calcOutput.className = "";
        calcOutput.textContent = `Result: ${resultText}`;
      }
      if (calcHistory) {
        renderHistoryEntry(calcHistory, expr, resultText, false);
      }
    } catch (error) {
      const msg = error instanceof Error ? error.message : String(error);
      if (calcOutput) {
        calcOutput.className = "error";
        calcOutput.textContent = `Error: ${msg}`;
      }
      if (calcHistory) {
        renderHistoryEntry(calcHistory, expr, `Error (${msg})`, true);
      }
    }
  });

  const bridgeForm = document.getElementById("bridge-form");
  const bridgeUrl = document.getElementById("bridge-url");
  const bridgeOutput = document.getElementById("bridge-output");

  bridgeForm?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const rawUrl = bridgeUrl?.value ?? "";
    if (!isAllowedLocalUrl(rawUrl)) {
      if (bridgeOutput) {
        bridgeOutput.className = "error";
        bridgeOutput.textContent = "Blocked: only http://127.0.0.1 or http://localhost targets are permitted.";
      }
      return;
    }
    try {
      const response = await fetch(rawUrl, { method: "GET" });
      const text = await response.text();
      if (bridgeOutput) {
        bridgeOutput.className = "";
        bridgeOutput.textContent = `HTTP ${response.status}: ${text.slice(0, 200)}`;
      }
    } catch (error) {
      if (bridgeOutput) {
        bridgeOutput.className = "error";
        bridgeOutput.textContent = `Connection failed: ${error instanceof Error ? error.message : String(error)}`;
      }
    }
  });
}
