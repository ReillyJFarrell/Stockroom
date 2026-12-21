import { randomUUID } from "node:crypto";
import { beforeEach, expect, test } from "vitest";
import { type Client, createClient } from "./support/api";

let client: Client;
let pantry: string;
let garage: string;

beforeEach(async () => {
  client = await createClient();
  pantry = (await client("POST", "/v1/locations", { name: "Pantry" })).body.id;
  garage = (await client("POST", "/v1/locations", { name: "Garage" })).body.id;
});

const add = async (fields: object) =>
  (await client("POST", "/v1/items", { locationId: pantry, ...fields })).body;

const find = async (query: string) =>
  (await client("GET", `/v1/items?${query}`)).body.items.map(
    (item: { name: string }) => item.name,
  );

test("an item only needs a name and a location", async () => {
  const res = await client("POST", "/v1/items", { locationId: pantry, name: "Rice" });
  expect(res.status).toBe(201);
  expect(res.body).toMatchObject({
    name: "Rice",
    barcode: null,
    quantity: 1,
    lowStockThreshold: null,
    expiresOn: null,
  });
  expect((await client("GET", `/v1/items/${res.body.id}`)).body).toEqual(res.body);
});

test("updating changes only the fields that were sent", async () => {
  const milk = await add({ name: "Milk", quantity: 2, expiresOn: "2027-01-05" });
  const res = await client("PATCH", `/v1/items/${milk.id}`, { quantity: 0 });
  expect(res.body).toMatchObject({ name: "Milk", quantity: 0, expiresOn: "2027-01-05" });

  const cleared = await client("PATCH", `/v1/items/${milk.id}`, { expiresOn: null });
  expect(cleared.body).toMatchObject({ quantity: 0, expiresOn: null });
});

test("deleted items are gone from every read", async () => {
  const milk = await add({ name: "Milk" });
  expect((await client("DELETE", `/v1/items/${milk.id}`)).status).toBe(204);
  expect((await client("GET", `/v1/items/${milk.id}`)).status).toBe(404);
  expect(await find("")).toEqual([]);
});

test("items can be searched by part of the name or by barcode", async () => {
  await add({ name: "Chopped Tomatoes", barcode: "3017620422003" });
  await add({ name: "100% juice" });
  await add({ name: "Rice" });
  expect(await find("search=tomato")).toEqual(["Chopped Tomatoes"]);
  expect(await find("search=3017620422003")).toEqual(["Chopped Tomatoes"]);
  // A percent sign is a character to look for, not a wildcard.
  expect(await find("search=%25")).toEqual(["100% juice"]);
});

test("expiringBy includes the date itself and anything already expired", async () => {
  await add({ name: "Old", expiresOn: "2026-12-01" });
  await add({ name: "On the day", expiresOn: "2026-12-28" });
  await add({ name: "Later", expiresOn: "2026-12-29" });
  await add({ name: "Never" });
  expect(await find("expiringBy=2026-12-28")).toEqual(["Old", "On the day"]);
});

test("runningLow means at or below the item's own threshold", async () => {
  await add({ name: "At", quantity: 2, lowStockThreshold: 2 });
  await add({ name: "Above", quantity: 3, lowStockThreshold: 2 });
  await add({ name: "No threshold", quantity: 0 });
  await add({ name: "Oil", quantity: 0, lowStockThreshold: 0, locationId: garage });
  expect(await find("runningLow=true")).toEqual(["At", "Oil"]);
  expect(await find(`runningLow=true&locationId=${garage}`)).toEqual(["Oil"]);
});

test.each([
  ["a negative quantity", { quantity: -1 }],
  ["a fractional quantity", { quantity: 1.5 }],
  ["a date that does not exist", { expiresOn: "2027-02-30" }],
  ["a blank name", { name: " " }],
])("rejects %s", async (_name, fields) => {
  const res = await client("POST", "/v1/items", {
    locationId: pantry,
    name: "Milk",
    ...fields,
  });
  expect(res.status).toBe(400);
});

test("items must go in one of the user's own locations", async () => {
  const stranger = await createClient();
  const theirs = await stranger("POST", "/v1/locations", { name: "Theirs" });
  for (const locationId of [randomUUID(), theirs.body.id]) {
    const res = await client("POST", "/v1/items", { locationId, name: "Milk" });
    expect(res.status).toBe(422);
  }
});

test("one user cannot read or change another's items", async () => {
  const milk = await add({ name: "Milk" });
  const stranger = await createClient();
  const path = `/v1/items/${milk.id}`;
  expect((await stranger("GET", "/v1/items")).body.items).toEqual([]);
  expect((await stranger("GET", path)).status).toBe(404);
  expect((await stranger("PATCH", path, { quantity: 9 })).status).toBe(404);
  expect((await stranger("DELETE", path)).status).toBe(404);
});

test("a location that still holds items cannot be deleted", async () => {
  const milk = await add({ name: "Milk" });
  const path = `/v1/locations/${pantry}`;
  expect((await client("DELETE", path)).status).toBe(409);
  await client("PATCH", `/v1/items/${milk.id}`, { locationId: garage });
  expect((await client("DELETE", path)).status).toBe(204);
});
