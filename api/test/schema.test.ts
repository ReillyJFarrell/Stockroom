import { randomUUID } from "node:crypto";
import { afterAll, expect, inject, test } from "vitest";
import { createDb } from "../src/db";

const db = createDb(inject("databaseUrl"));
afterAll(() => db.destroy());

async function createUserWithLocation() {
  const user = await db
    .insertInto("users")
    .values({ auth_subject: randomUUID() })
    .returningAll()
    .executeTakeFirstOrThrow();
  const location = await db
    .insertInto("locations")
    .values({ user_id: user.id, id: randomUUID(), name: "Pantry", version: 1 })
    .returningAll()
    .executeTakeFirstOrThrow();
  return { user, location };
}

test("an expiry date comes back as the same calendar day", async () => {
  const { user, location } = await createUserWithLocation();
  const item = await db
    .insertInto("items")
    .values({
      user_id: user.id,
      id: randomUUID(),
      location_id: location.id,
      name: "Milk",
      quantity: 1,
      expires_on: "2027-01-05",
      version: 1,
    })
    .returningAll()
    .executeTakeFirstOrThrow();
  expect(item.expires_on).toBe("2027-01-05");
  expect(item.version).toBe(1);
});

test("an item cannot use another user's location", async () => {
  const alice = await createUserWithLocation();
  const bob = await createUserWithLocation();
  const insert = db
    .insertInto("items")
    .values({
      user_id: alice.user.id,
      id: randomUUID(),
      location_id: bob.location.id,
      name: "Milk",
      quantity: 1,
      version: 1,
    })
    .execute();
  await expect(insert).rejects.toThrow(/foreign key/);
});
