<!-- SPDX-License-Identifier: Apache-2.0 -->
# Zalmoxis community interoperability status example

This newly authored illustrative document is licensed under Apache License 2.0
(see ../../LICENSES/Apache-2.0.txt). It is an example, not a guarantee of
the current MCP schema or a production API contract.

A status response should distinguish availability, authorization and acceptance.
For example: a local service can be available while a remote client is not
authorized, or a request can be accepted while execution is still pending.
Do not report an operation as complete until completion is verified.
