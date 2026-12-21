import { randomUUID } from "node:crypto";
import { beforeEach, expect, test } from "vitest";
import { type Client, createClient } from "./support/api";

let client: Client;
beforeEach(async () => {
  client = await createClient();
});

test("locations can be added, listed by name, renamed and deleted", async () => {
  const pantry = await client("POST", "/v1/locations", { name: "  Pantry " });
  expect(pantry.status).toBe(201);
  expect(pantry.body.name).toBe("Pantry");
  await client("POST", "/v1/locations", { name: "Garage" });

  const renamed = await client("PATCH", `/v1/locations/${pantry.body.id}`, {
    name: "Attic",
  });
  expect(renamed.body.version).toBeGreaterThan(pantry.body.version);

  const names = async () =>
    (await client("GET", "/v1/locations")).body.locations.map(
      (l: { name: string }) => l.name,
    );
  expect(await names()).toEqual(["Attic", "Garage"]);

  expect((await client("DELETE", `/v1/locations/${pantry.body.id}`)).status).toBe(204);
  expect(await names()).toEqual(["Garage"]);
  expect((await client("DELETE", `/v1/locations/${pantry.body.id}`)).status).toBe(404);
});

test("a device can choose the id, but only once", async () => {
  const id = randomUUID();
  const first = await client("POST", "/v1/locations", { id, name: "Pantry" });
  expect(first.body.id).toBe(id);
  const second = await client("POST", "/v1/locations", { id, name: "Garage" });
  expect(second.status).toBe(409);
});

test("bad input is a 400 that names the field", async () => {
  const blank = await client("POST", "/v1/locations", { name: "   " });
  expect(blank.status).toBe(400);
  expect(blank.body.error.message).toMatch(/^name:/);
  expect((await client("PATCH", "/v1/locations/not-an-id", { name: "x" })).status).toBe(
    400,
  );
});

test("one user cannot see or change another's locations", async () => {
  const { body: pantry } = await client("POST", "/v1/locations", { name: "Pantry" });
  const stranger = await createClient();
  const path = `/v1/locations/${pantry.id}`;
  expect((await stranger("GET", "/v1/locations")).body.locations).toEqual([]);
  expect((await stranger("PATCH", path, { name: "Mine" })).status).toBe(404);
  expect((await stranger("DELETE", path)).status).toBe(404);
});
