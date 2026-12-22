import { randomUUID } from "node:crypto";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { requireEnv } from "../src/config";
import { app, type Client, createClient, signToken } from "./support/api";

let client: Client;
let pantry: string;

beforeEach(async () => {
  client = await createClient();
  pantry = (await client("POST", "/v1/locations", { name: "Pantry" })).body.id;
});

afterEach(() => vi.unstubAllEnvs());

const add = (fields: object) =>
  client("POST", "/v1/items", { locationId: pantry, name: "Rice", ...fields });

test.each([
  ["the longest name", { name: "x".repeat(200) }],
  ["the longest barcode", { barcode: "9".repeat(64) }],
  ["the biggest quantity", { quantity: 1_000_000 }],
  ["a leap day", { expiresOn: "2028-02-29" }],
])("accepts %s", async (_name, fields) => {
  const res = await add(fields);
  expect(res.status).toBe(201);
  expect(res.body).toMatchObject(fields);
});

test.each([
  ["a name that is too long", { name: "x".repeat(201) }],
  ["a barcode that is too long", { barcode: "9".repeat(65) }],
  ["a barcode with a space", { barcode: "12 34" }],
  ["an empty barcode", { barcode: "" }],
  ["a quantity that is too big", { quantity: 1_000_001 }],
  ["a quantity in words", { quantity: "two" }],
  ["a negative low-stock threshold", { lowStockThreshold: -1 }],
  ["a date with a time", { expiresOn: "2027-01-05T00:00:00Z" }],
  ["an id that is not a UUID", { id: "rice" }],
])("rejects %s", async (_name, fields) => {
  const res = await add(fields);
  expect(res.status).toBe(400);
  expect(res.body.error.code).toBe("invalid_request");
});

test("a location name can have 100 letters but not 101", async () => {
  const create = (length: number) =>
    client("POST", "/v1/locations", { name: "x".repeat(length) });
  expect((await create(100)).status).toBe(201);
  expect((await create(101)).status).toBe(400);
});

test.each(["expiringBy=soon", "runningLow=maybe", "locationId=pantry", "search="])(
  "rejects the filter %s",
  async (query) => {
    expect((await client("GET", `/v1/items?${query}`)).status).toBe(400);
  },
);

test.each([
  ["no cursor", {}],
  ["a negative cursor", { cursor: -1 }],
  ["a row without an id", { cursor: 0, locations: [{ baseVersion: 0, name: "Attic" }] }],
  [
    "more than 500 rows",
    {
      cursor: 0,
      locations: Array.from({ length: 501 }, () => ({
        id: randomUUID(),
        baseVersion: 0,
        name: "Attic",
      })),
    },
  ],
])("a sync with %s is refused and saves nothing", async (_name, body) => {
  expect((await client("POST", "/v1/sync", body)).status).toBe(400);
  expect((await client("GET", "/v1/locations")).body.locations).toHaveLength(1);
});

test("a body that is not JSON is a 400", async () => {
  const res = await app.request("/v1/locations", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${await signToken()}`,
      "Content-Type": "application/json",
    },
    body: "{",
  });
  expect(res.status).toBe(400);
});

test("an unknown address is a 404 in the usual format", async () => {
  const res = await app.request("/nothing-here");
  expect(res.status).toBe(404);
  expect(await res.json()).toEqual({
    error: { code: "not_found", message: "No such endpoint" },
  });
});

test("a missing setting is named", () => {
  vi.stubEnv("STOCKROOM_TEST_SETTING", "");
  expect(() => requireEnv("STOCKROOM_TEST_SETTING")).toThrow("STOCKROOM_TEST_SETTING");
  vi.stubEnv("STOCKROOM_TEST_SETTING", "value");
  expect(requireEnv("STOCKROOM_TEST_SETTING")).toBe("value");
});
