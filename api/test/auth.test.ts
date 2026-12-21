import { randomUUID } from "node:crypto";
import { createServer } from "node:http";
import type { AddressInfo } from "node:net";
import { generateKeyPair } from "jose";
import { expect, test, vi } from "vitest";
import { createApp } from "../src/app";
import { createTokenVerifier } from "../src/auth/tokens";
import { findOrCreateUser } from "../src/services/users";
import { app, audience, db, signToken } from "./support/api";

const request = (authorization?: string) =>
  app.request("/v1/anything", {
    headers: authorization ? { Authorization: authorization } : {},
  });

test("a valid token gets past sign-in", async () => {
  const res = await request(`Bearer ${await signToken()}`);
  expect(res.status).toBe(404);
});

test.each([
  ["no token", async () => undefined],
  ["a token that is not a JWT", async () => "Bearer nonsense"],
  ["an expired token", async () => `Bearer ${await signToken({ expiresAt: 1 })}`],
  [
    "a token for another API",
    async () => `Bearer ${await signToken({ tokenAudience: "https://other.test" })}`,
  ],
  [
    "a token from another issuer",
    async () => `Bearer ${await signToken({ tokenIssuer: "https://evil.test/" })}`,
  ],
  [
    "a token signed with another key",
    async () =>
      `Bearer ${await signToken({ key: (await generateKeyPair("RS256")).privateKey })}`,
  ],
])("rejects %s", async (_name, authorization) => {
  const res = await request(await authorization());
  expect(res.status).toBe(401);
});

test("an outage at the sign-in provider is a 500, not a 401", async () => {
  const log = vi.spyOn(console, "error").mockImplementation(() => {});
  const provider = createServer((_req, res) => res.writeHead(503).end());
  await new Promise<void>((resolve) => provider.listen(0, "127.0.0.1", resolve));
  const { port } = provider.address() as AddressInfo;
  const downApp = createApp({
    db,
    verifyToken: createTokenVerifier({ issuer: `http://127.0.0.1:${port}/`, audience }),
  });
  const res = await downApp.request("/v1/anything", {
    headers: { Authorization: `Bearer ${await signToken()}` },
  });
  provider.close();
  expect(res.status).toBe(500);
  expect(await res.json()).toEqual({
    error: { code: "internal", message: "Something went wrong" },
  });
  log.mockRestore();
});

test("simultaneous first requests create one user", async () => {
  const subject = randomUUID();
  const ids = await Promise.all(
    Array.from({ length: 5 }, () => findOrCreateUser(db, subject)),
  );
  expect(new Set(ids).size).toBe(1);
});
