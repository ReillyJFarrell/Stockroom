import { randomUUID } from "node:crypto";
import type { Selectable } from "kysely";
import type { Db, ItemsTable } from "../db";
import { ApiError } from "../errors";
import { locationExists } from "./locations";
import { writeAsUser } from "./writes";

export interface ItemFields {
  locationId: string;
  name: string;
  barcode: string | null;
  quantity: number;
  /** Running low at or below this quantity. Null turns the warning off. */
  lowStockThreshold: number | null;
  /** YYYY-MM-DD */
  expiresOn: string | null;
}

export interface Item extends ItemFields {
  id: string;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export type NewItem = ItemFields & { id?: string | undefined };
export type ItemChanges = { [K in keyof ItemFields]?: ItemFields[K] | undefined };

export interface ItemFilters {
  locationId?: string | undefined;
  /** Matches part of the name, or the whole barcode. */
  search?: string | undefined;
  /** Items that expire on or before this date, including ones already expired. */
  expiringBy?: string | undefined;
  runningLow?: boolean | undefined;
}

export function toItem(row: Selectable<ItemsTable>): Item {
  return {
    id: row.id,
    locationId: row.location_id,
    name: row.name,
    barcode: row.barcode,
    quantity: row.quantity,
    lowStockThreshold: row.low_stock_threshold,
    expiresOn: row.expires_on,
    version: row.version,
    createdAt: row.created_at.toISOString(),
    updatedAt: row.updated_at.toISOString(),
  };
}

/** An undefined field gives an undefined column, which Kysely leaves unchanged. */
export const toColumns = <T extends ItemChanges>(fields: T) => ({
  location_id: fields.locationId as T["locationId"],
  name: fields.name as T["name"],
  barcode: fields.barcode as T["barcode"],
  quantity: fields.quantity as T["quantity"],
  low_stock_threshold: fields.lowStockThreshold as T["lowStockThreshold"],
  expires_on: fields.expiresOn as T["expiresOn"],
});

const notFound = () => new ApiError(404, "item_not_found", "Item not found");

export async function listItems(
  db: Db,
  userId: string,
  { locationId, search, expiringBy, runningLow }: ItemFilters = {},
): Promise<Item[]> {
  let query = db
    .selectFrom("items")
    .selectAll()
    .where("user_id", "=", userId)
    .where("deleted_at", "is", null);

  if (locationId) query = query.where("location_id", "=", locationId);
  if (search) {
    const pattern = `%${search.replace(/[\\%_]/g, "\\$&")}%`;
    query = query.where((eb) =>
      eb.or([eb("name", "ilike", pattern), eb("barcode", "=", search)]),
    );
  }
  if (expiringBy) query = query.where("expires_on", "<=", expiringBy);
  if (runningLow) query = query.whereRef("quantity", "<=", "low_stock_threshold");

  const rows = await query
    .orderBy("expires_on", (order) => order.asc().nullsLast())
    .orderBy("name")
    .orderBy("id")
    .execute();
  return rows.map(toItem);
}

export async function getItem(db: Db, userId: string, id: string): Promise<Item> {
  const row = await db
    .selectFrom("items")
    .selectAll()
    .where("user_id", "=", userId)
    .where("id", "=", id)
    .where("deleted_at", "is", null)
    .executeTakeFirst();
  if (!row) throw notFound();
  return toItem(row);
}

export function createItem(
  db: Db,
  userId: string,
  { id = randomUUID(), ...fields }: NewItem,
): Promise<Item> {
  return writeAsUser(db, userId, async (trx, version) => {
    await requireLocation(trx, userId, fields.locationId);
    const row = await trx
      .insertInto("items")
      .values({ user_id: userId, id, ...toColumns(fields), version })
      .onConflict((oc) => oc.columns(["user_id", "id"]).doNothing())
      .returningAll()
      .executeTakeFirst();
    if (!row) throw new ApiError(409, "id_taken", "An item with this id already exists");
    return toItem(row);
  });
}

export function updateItem(
  db: Db,
  userId: string,
  id: string,
  changes: ItemChanges,
): Promise<Item> {
  return writeAsUser(db, userId, async (trx, version) => {
    if (changes.locationId) await requireLocation(trx, userId, changes.locationId);
    const row = await trx
      .updateTable("items")
      .set({ ...toColumns(changes), version, updated_at: new Date() })
      .where("user_id", "=", userId)
      .where("id", "=", id)
      .where("deleted_at", "is", null)
      .returningAll()
      .executeTakeFirst();
    if (!row) throw notFound();
    return toItem(row);
  });
}

export function deleteItem(db: Db, userId: string, id: string): Promise<void> {
  return writeAsUser(db, userId, async (trx, version) => {
    const row = await trx
      .updateTable("items")
      .set({ deleted_at: new Date(), updated_at: new Date(), version })
      .where("user_id", "=", userId)
      .where("id", "=", id)
      .where("deleted_at", "is", null)
      .returning("id")
      .executeTakeFirst();
    if (!row) throw notFound();
  });
}

async function requireLocation(db: Db, userId: string, id: string): Promise<void> {
  if (!(await locationExists(db, userId, id))) {
    throw new ApiError(422, "location_not_found", "That location does not exist");
  }
}
