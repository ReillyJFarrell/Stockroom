import { serve } from "@hono/node-server";
import { createApp } from "./app";
import { createTokenVerifier } from "./auth/tokens";
import { requireEnv } from "./config";
import { createDb } from "./db";

/** Runs the API on this computer. In AWS, lambda.ts is the entry point. */
const app = createApp({
  db: createDb(requireEnv("DATABASE_URL")),
  verifyToken: createTokenVerifier({
    issuer: requireEnv("AUTH_ISSUER"),
    audience: requireEnv("AUTH_AUDIENCE"),
  }),
});

const port = Number(process.env.PORT ?? 3000);
serve({ fetch: app.fetch, port }, () => console.log(`API on http://localhost:${port}`));
