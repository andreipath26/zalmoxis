# Multi-Device Qualification Matrix & Test Protocol

**Phase:** Phase 7 Launch & Device Qualification  
**Target Architecture:** ARM64-v8a (Android), x86_64 (Linux/Desktop)

| Device Profile | SoC / Hardware | RAM Tier | Target Quantization | Measured / Simulated Tok/s | Thermal Ceiling |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Tier 1 (Flagship Edge)** | Snapdragon 8 Gen 3 / Gen 4 | 12GB–16GB | Q4_K_M (3B–7B) | 28–35 tok/s | Sustained < 39°C |
| **Tier 2 (Mid-Range Edge)** | Snapdragon 7+ Gen 2 / Tensor G3 | 8GB | Q4_K_M (2B–3B) | 18–24 tok/s | Sustained < 41°C |
| **Tier 3 (Budget / Tactical)** | Snapdragon 695 / MediaTek D7050 | 6GB | Q4_0 (1B–2B) | 10–14 tok/s | Throttle at 42°C |
| **Workstation (Desktop)** | AMD Ryzen 9 / Apple M-Series | 32GB–64GB | Q8_0 / FP16 | 45–70 tok/s | Desktop Cooling |
| **Server (Linux Daemon)** | Intel Xeon / AMD EPYC | 64GB+ | GGUF / ExLlamaV2 | 60–120 tok/s | Rack Cooling |

## Automated Acceptance Gates
1. Unit Test Suite Pass Rate: 100%.
2. Peak Memory Footprint: Never exceeds 45% of total device physical RAM.
3. Zero Crash on Low Memory: `onTrimMemory` hooks release temporary caches.
