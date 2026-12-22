import { randomUUID } from "node:crypto";
import { serve } from "@hono/node-server";
import { createLocalJWKSet, exportJWK, generateKeyPair, SignJWT } from "jose";
import pg from "pg";
import { createApp } from "../../src/app";
import { createTokenVerifier } from "../../src/auth/tokens";
import { createDb } from "../../src/db";
import { migrate } from "../../src/db/migrate";

/**
 * Runs the real API for the Android sync tests, on its own database. It signs its
 * own tokens, so it needs no Auth0 account. Anyone who can reach it can get a
 * token for any user, so it only listens on this computer.
 */
const adminUrl =
  process.env.TEST_DATABASE_URL ??
  "postgres://stockroom:stockroom@localhost:5432/postgres";
const name = `stockroom_android_${randomUUID().replaceAll("-", "")}`;
const admin = new pg.Client({ connectionString: adminUrl });
await admin.connect();
await admin.query(`CREATE DATABASE ${name}`);
const url = new URL(adminUrl);
url.pathname = `/${name}`;
await migrate(url.href);

const issuer = "https://stockroom-test.example/";
const audience = "stockroom-api";
const { privateKey, publicKey } = await generateKeyPair("RS256");
const keys = createLocalJWKSet({
  keys: [{ ...(await exportJWK(publicKey)), alg: "RS256" }],
});
const db = createDb(url.href);
const app = createApp({
  db,
  verifyToken: createTokenVerifier({ issuer, audience, keys }),
});

const server = serve({
  port: Number(process.env.PORT ?? 3999),
  hostname: "127.0.0.1",
  fetch: async (request) => {
    if (new URL(request.url).pathname !== "/test-token") return app.fetch(request);
    const token = await new SignJWT()
      .setProtectedHeader({ alg: "RS256" })
      .setSubject(`test|${randomUUID()}`)
      .setIssuer(issuer)
      .setAudience(audience)
      .setIssuedAt()
      .setExpirationTime("1h")
      .sign(privateKey);
    return new Response(token);
  },
});

for (const signal of ["SIGINT", "SIGTERM"]) {
  process.once(signal, async () => {
    server.close();
    await db.destroy();
    await admin.query(`DROP DATABASE ${name} WITH (FORCE)`);
    await admin.end();
    process.exit(0);
  });
}
