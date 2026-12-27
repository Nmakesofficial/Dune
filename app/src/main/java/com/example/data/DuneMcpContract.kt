package com.example.data

/** What a website or app must expose so Dune can connect to it. */
object DuneMcpContract {
    const val RULES = " DUNE MCP (only because the user asked): add to the user's own stack an HTTPS POST `/mcp` endpoint speaking JSON-RPC 2.0 " +
        "with methods initialize, notifications/initialized, tools/list and tools/call. Require `Authorization: Bearer <token>` read from a server " +
        "environment variable MCP_AUTH_TOKEN, compared in constant time; never hardcode it or ship it in client code. Expose only narrow, validated tools " +
        "for the content the owner wants to edit; no arbitrary code, shell, SQL or file access. Sanitize rendered content. A static site or a mobile app " +
        "needs a small backend or serverless function that owns the editable data. README: deploy steps, set the secret, then in Dune open " +
        "Connectors > Website MCP and enter the site URL, the /mcp URL and the token. For an existing project return only the files to add or change."
}
