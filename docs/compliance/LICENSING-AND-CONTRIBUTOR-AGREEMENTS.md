# Licensing, Contributor Agreements & Upstream IP Audit

**Status:** Approved  
**Date:** 2026-11-30  
**Phase:** Foundation & Appendix C

## 1. Project Licensing
- **Repository Core:** Licensed under the Apache License, Version 2.0.
- **Client Application (`android/`):** Apache 2.0 with Jetpack Compose components.
- **Server & CLI (`server/`, `desktop/`):** Apache 2.0.

## 2. Upstream Dependencies & Licenses
- **Google AI Edge / LiteRT:** Apache 2.0.
- **llama.cpp / KILN:** MIT License.
- **Model Weights (Gemma 2, FunctionGemma, Llama 3.2):**
  - Governed by respective open model licenses (Gemma Terms of Use, Llama 3.2 Community License).
  - Weights are user-downloaded or side-loaded; never bundled in the repository binary.
- **Model Context Protocol (MCP) SDK:** MIT License.
- **Jetpack Compose & Kotlin Multiplatform:** Apache 2.0.

## 3. Contributor License Agreement (CLA)
All outside contributions require sign-off using the Developer Certificate of Origin (DCO 1.1) via `git commit -s`, certifying that contributions originate from authorized authors and are licensed under Apache 2.0.
