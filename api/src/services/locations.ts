import { randomUUID } from "node:crypto";
import type { Selectable } from "kysely";
import type { Db, LocationsTable } from "../db";
import { ApiError } from "../errors";
import { writeAsUser } from "./writes";

export interface Location {
  id: string;
  name: string;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface NewLocation {
  id?: string | undefined;
  name: string;
}

export function toLocation(row: Selectable<LocationsTable>): Location {
  return {
    id: row.id,
    name: row.name,
    version: row.version,
    createdAt: row.created_at.toISOString(),
    updatedAt: row.updated_at.toISOString(),
  };
}

const notFound = () => new ApiError(404, "location_not_found", "Location not found");

export async function listLocations(db: Db, userId: string): Promise<Location[]> {
  const rows = await db
    .selectFrom("locations")
    .selectAll()
    .where("user_id", "=", userId)
    .where("deleted_at", "is", null)
    .orderBy("name")
    .orderBy("id")
    .execute();
  return rows.map(toLocation);
}

export function createLocation(
  db: Db,
  userId: string,
  { id = randomUUID(), name }: NewLocation,
): Promise<Location> {
  return writeAsUser(db, userId, async (trx, version) => {
    const row = await trx
      .insertInto("locations")
      .values({ user_id: userId, id, name, version })
      .onConflict((oc) => oc.columns(["user_id", "id"]).doNothing())
      .returningAll()
      .executeTakeFirst();
    if (!row)
      throw new ApiError(409, "id_taken", "A location with this id already exists");
    return toLocation(row);
  });
}

export function renameLocation(
  db: Db,
  userId: string,
  id: string,
  name: string,
): Promise<Location> {
  return writeAsUser(db, userId, async (trx, version) => {
    const row = await trx
      .updateTable("locations")
      .set({ name, version, updated_at: new Date() })
      .where("user_id", "=", userId)
      .where("id", "=", id)
      .where("deleted_at", "is", null)
      .returningAll()
      .executeTakeFirst();
    if (!row) throw notFound();
    return toLocation(row);
  });
}

/** Refuses while the location still holds items, so none are left without a home. */
export function deleteLocation(db: Db, userId: string, id: string): Promise<void> {
  return writeAsUser(db, userId, async (trx, version) => {
    if (await hasItems(trx, userId, id)) {
      throw new ApiError(
        409,
        "location_not_empty",
        "Move or delete the items in this location first",
      );
    }
    const row = await trx
      .updateTable("locations")
      .set({ deleted_at: new Date(), updated_at: new Date(), version })
      .where("user_id", "=", userId)
      .where("id", "=", id)
      .where("deleted_at", "is", null)
      .returning("id")
      .executeTakeFirst();
    if (!row) throw notFound();
  });
}

export async function hasItems(
  db: Db,
  userId: string,
  locationId: string,
): Promise<boolean> {
  const item = await db
    .selectFrom("items")
    .select("id")
    .where("user_id", "=", userId)
    .where("location_id", "=", locationId)
    .where("deleted_at", "is", null)
    .limit(1)
    .executeTakeFirst();
  return item !== undefined;
}

export async function locationExists(
  db: Db,
  userId: string,
  id: string,
): Promise<boolean> {
  const row = await db
    .selectFrom("locations")
    .select("id")
    .where("user_id", "=", userId)
    .where("id", "=", id)
    .where("deleted_at", "is", null)
    .executeTakeFirst();
  return row !== undefined;
}
