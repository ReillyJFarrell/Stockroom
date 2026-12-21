import { randomUUID } from "node:crypto";
import { beforeEach, expect, test } from "vitest";
import { type Client, createClient } from "./support/api";

let client: Client;
beforeEach(async () => {
  client = await createClient();
});

const sync = async (body: object) => {
  const res = await client("POST", "/v1/sync", { cursor: 0, ...body });
  expect(res.status).toBe(200);
  return res.body;
};

const newLocation = (name = "Pantry") => ({ id: randomUUID(), baseVersion: 0, name });
const newItem = (locationId: string, name = "Milk") => ({
  id: randomUUID(),
  baseVersion: 0,
  locationId,
  name,
  quantity: 1,
});

/** Syncs one location holding one item, as a phone would on its first run. */
async function stock() {
  const location = newLocation();
  const item = newItem(location.id);
  const { cursor } = await sync({ locations: [location], items: [item] });
  return { location, item, cursor };
}

test("a location and its items made offline arrive together", async () => {
  const { location, item, cursor } = await stock();
  const secondPhone = await sync({});
  expect(secondPhone).toMatchObject({
    cursor,
    locations: [{ id: location.id, name: "Pantry", deleted: false }],
    items: [{ id: item.id, name: "Milk", deleted: false }],
    conflicts: [],
  });
});

test("only changes after the cursor come back, whichever way they were made", async () => {
  const { item, cursor } = await stock();
  expect(await sync({ cursor })).toEqual({
    cursor,
    locations: [],
    items: [],
    conflicts: [],
  });

  await client("PATCH", `/v1/items/${item.id}`, { quantity: 5 });
  const update = await sync({ cursor });
  expect(update.locations).toEqual([]);
  expect(update.items).toMatchObject([{ id: item.id, quantity: 5 }]);
  expect(update.cursor).toBeGreaterThan(cursor);
});

test("deletes reach other devices", async () => {
  const { item, cursor } = await stock();
  await client("DELETE", `/v1/items/${item.id}`);
  expect((await sync({ cursor })).items).toMatchObject([{ id: item.id, deleted: true }]);
});

test("when two phones edit the same item, the first to sync wins", async () => {
  const { item, cursor } = await stock();
  const edit = { ...item, baseVersion: cursor };
  const first = await sync({ cursor, items: [{ ...edit, quantity: 7 }] });
  expect(first.conflicts).toEqual([]);

  const second = await sync({ cursor, items: [{ ...edit, quantity: 3 }] });
  expect(second.conflicts).toEqual([{ type: "item", id: item.id, reason: "stale" }]);
  expect(second.items).toMatchObject([{ id: item.id, quantity: 7 }]);
});

test("a conflict returns the server's row even when the cursor is past it", async () => {
  const { item, cursor } = await stock();
  const result = await sync({ cursor, items: [{ ...item, quantity: 9 }] });
  expect(result.items).toMatchObject([{ id: item.id, quantity: 1 }]);
});

test("one conflict does not block the other changes", async () => {
  const { location, item, cursor } = await stock();
  const rice = newItem(location.id, "Rice");
  const result = await sync({ cursor, items: [{ ...item, quantity: 9 }, rice] });
  expect(result.conflicts).toHaveLength(1);
  expect((await client("GET", `/v1/items/${rice.id}`)).status).toBe(200);
});

test("resending after a lost response changes nothing", async () => {
  const location = newLocation();
  const request = { locations: [location], items: [newItem(location.id)] };
  const lost = await sync(request);
  const retry = await sync(request);
  expect(retry.locations).toEqual(lost.locations);
  expect(retry.items).toEqual(lost.items);
});

test("a location can be deleted in the same sync as its items", async () => {
  const { location, item, cursor } = await stock();
  const result = await sync({
    cursor,
    locations: [{ ...location, baseVersion: cursor, deleted: true }],
    items: [{ ...item, baseVersion: cursor, deleted: true }],
  });
  expect(result.conflicts).toEqual([]);
  expect((await client("GET", "/v1/locations")).body.locations).toEqual([]);
});

test("a location is kept if another device put something in it", async () => {
  const { location, cursor } = await stock();
  const result = await sync({
    cursor,
    locations: [{ ...location, baseVersion: cursor, deleted: true }],
  });
  expect(result.conflicts).toEqual([
    { type: "location", id: location.id, reason: "location_not_empty" },
  ]);
  expect(result.locations).toMatchObject([{ id: location.id, deleted: false }]);
});

test("an item whose location was deleted elsewhere is a conflict", async () => {
  const { body: garage } = await client("POST", "/v1/locations", { name: "Garage" });
  await client("DELETE", `/v1/locations/${garage.id}`);
  const item = newItem(garage.id);
  const result = await sync({ items: [item] });
  expect(result.conflicts).toEqual([
    { type: "item", id: item.id, reason: "location_not_found" },
  ]);
});

test("a row added and deleted before syncing is ignored", async () => {
  const location = { ...newLocation(), deleted: true };
  const item = { ...newItem(location.id), deleted: true };
  expect(await sync({ locations: [location], items: [item] })).toMatchObject({
    locations: [],
    items: [],
    conflicts: [],
  });
});

test("simultaneous writes each get their own version", async () => {
  const created = await Promise.all(
    Array.from({ length: 8 }, (_, i) =>
      client("POST", "/v1/locations", { name: `Shelf ${i}` }),
    ),
  );
  const versions = created.map((res) => res.body.version).sort((a, b) => a - b);
  expect(versions).toEqual([1, 2, 3, 4, 5, 6, 7, 8]);
});

test("the same id from two users stays two separate rows", async () => {
  const { item, location } = await stock();
  const stranger = await createClient();
  const theirs = await stranger("POST", "/v1/sync", {
    cursor: 0,
    locations: [{ ...location, name: "Theirs" }],
    items: [{ ...item, name: "Their milk" }],
  });
  expect(theirs.body.conflicts).toEqual([]);
  expect((await client("GET", `/v1/items/${item.id}`)).body.name).toBe("Milk");
});
