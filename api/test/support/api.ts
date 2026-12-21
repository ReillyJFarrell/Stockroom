import { randomUUID } from "node:crypto";
import { createLocalJWKSet, exportJWK, generateKeyPair, SignJWT } from "jose";
import { inject } from "vitest";
import { createApp } from "../../src/app";
import { createTokenVerifier } from "../../src/auth/tokens";
import { createDb } from "../../src/db";

export const issuer = "https://stockroom-test.example/";
export const audience = "https://api.stockroom.test";

const { privateKey, publicKey } = await generateKeyPair("RS256");
const keys = createLocalJWKSet({
  keys: [{ ...(await exportJWK(publicKey)), alg: "RS256" }],
});

export const db = createDb(inject("databaseUrl"));
export const app = createApp({
  db,
  verifyToken: createTokenVerifier({ issuer, audience, keys }),
});

export function signToken({
  subject = `auth0|${randomUUID()}`,
  tokenAudience = audience,
  tokenIssuer = issuer,
  expiresAt = "5m" as string | number,
  key = privateKey,
} = {}) {
  return new SignJWT()
    .setProtectedHeader({ alg: "RS256" })
    .setSubject(subject)
    .setIssuer(tokenIssuer)
    .setAudience(tokenAudience)
    .setIssuedAt()
    .setExpirationTime(expiresAt)
    .sign(key);
}

/** A signed-in user with their own empty stockroom. */
export async function createClient() {
  const token = await signToken();
  return async (method: string, path: string, body?: unknown) => {
    const res = await app.request(path, {
      method,
      headers: {
        Authorization: `Bearer ${token}`,
        ...(body !== undefined && { "Content-Type": "application/json" }),
      },
      ...(body !== undefined && { body: JSON.stringify(body) }),
    });
    const text = await res.text();
    // biome-ignore lint/suspicious/noExplicitAny: tests assert on the shape
    return { status: res.status, body: (text ? JSON.parse(text) : undefined) as any };
  };
}

export type Client = Awaited<ReturnType<typeof createClient>>;
