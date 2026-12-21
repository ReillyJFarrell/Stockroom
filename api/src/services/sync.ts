import type { Transaction } from "kysely";
import type { Database, Db } from "../db";
import { type Item, type ItemFields, toColumns, toItem } from "./items";
import { hasItems, type Location, locationExists, toLocation } from "./locations";
import { writeAsUser } from "./writes";

interface PushedRow {
  id: string;
  /** The version this device last saw for the row, or 0 if it made the row. */
  baseVersion: number;
  deleted: boolean;
}

export type PushedLocation = PushedRow & { name: string };
export type PushedItem = PushedRow & ItemFields;

export interface SyncRequest {
  /** The cursor from the last sync, or 0 to fetch everything. */
  cursor: number;
  locations: PushedLocation[];
  items: PushedItem[];
}

export type ConflictReason =
  /** Someone changed the row after this device last saw it. */
  | "stale"
  /** The item's location was deleted on another device. */
  | "location_not_found"
  /** The location still holds items, perhaps added on another device. */
  | "location_not_empty";

export interface Conflict {
  type: "location" | "item";
  id: string;
  reason: ConflictReason;
}

type Synced<T> = T & { deleted: boolean };

export interface SyncResult {
  cursor: number;
  locations: Synced<Location>[];
  items: Synced<Item>[];
  conflicts: Conflict[];
}

/**
 * Saves a device's offline changes, then returns everything it hasn't seen.
 *
 * A pushed row is saved only if nobody has changed it since the device last saw
 * it. Otherwise the server's copy wins, and the row is listed as a conflict and
 * returned, so the device can replace its own. Resending the same request after a
 * lost response is therefore safe: the rows come back as conflicts that already
 * hold the device's own values.
 */
export function sync(db: Db, userId: string, request: SyncRequest): Promise<SyncResult> {
  if (request.locations.length === 0 && request.items.length === 0) {
    // One snapshot for all the reads, so the cursor matches the rows.
    return db
      .transaction()
      .setIsolationLevel("repeatable read")
      .execute(async (trx) => {
        const { sync_version } = await trx
          .selectFrom("users")
          .select("sync_version")
          .where("id", "=", userId)
          .executeTakeFirstOrThrow();
        return readChanges(trx, userId, request.cursor, sync_version, []);
      });
  }

  return writeAsUser(db, userId, async (trx, version) => {
    const conflicts: Conflict[] = [];
    const attempt = async (
      type: Conflict["type"],
      id: string,
      save: () => Promise<ConflictReason | undefined>,
    ) => {
      const reason = await save();
      if (reason) conflicts.push({ type, id, reason });
    };

    // New locations go first so items can use them, and deleted ones go last so
    // their items can be moved out or deleted first.
    for (const row of request.locations.filter((l) => !l.deleted)) {
      await attempt("location", row.id, () => saveLocation(trx, userId, version, row));
    }
    for (const row of request.items) {
      await attempt("item", row.id, () => saveItem(trx, userId, version, row));
    }
    for (const row of request.locations.filter((l) => l.deleted)) {
      await attempt("location", row.id, () => saveLocation(trx, userId, version, row));
    }

    return readChanges(trx, userId, request.cursor, version, conflicts);
  });
}

async function saveLocation(
  trx: Transaction<Database>,
  userId: string,
  version: number,
  row: PushedLocation,
): Promise<ConflictReason | undefined> {
  const current = await trx
    .selectFrom("locations")
    .select("version")
    .where("user_id", "=", userId)
    .where("id", "=", row.id)
    .executeTakeFirst();
  if (current && current.version !== row.baseVersion) return "stale";
  // Added and deleted before it was ever synced, so there is nothing to save.
  if (!current && row.deleted) return;
  if (row.deleted && (await hasItems(trx, userId, row.id))) return "location_not_empty";

  const values = {
    name: row.name,
    version,
    updated_at: new Date(),
    deleted_at: row.deleted ? new Date() : null,
  };
  await trx
    .insertInto("locations")
    .values({ user_id: userId, id: row.id, ...values })
    .onConflict((oc) => oc.columns(["user_id", "id"]).doUpdateSet(values))
    .execute();
}

async function saveItem(
  trx: Transaction<Database>,
  userId: string,
  version: number,
  row: PushedItem,
): Promise<ConflictReason | undefined> {
  const current = await trx
    .selectFrom("items")
    .select("version")
    .where("user_id", "=", userId)
    .where("id", "=", row.id)
    .executeTakeFirst();
  if (current && current.version !== row.baseVersion) return "stale";

  if (row.deleted) {
    // Only marks the row, since its location may be gone by now.
    await trx
      .updateTable("items")
      .set({ version, updated_at: new Date(), deleted_at: new Date() })
      .where("user_id", "=", userId)
      .where("id", "=", row.id)
      .execute();
    return;
  }
  if (!(await locationExists(trx, userId, row.locationId))) return "location_not_found";

  const values = {
    ...toColumns<ItemFields>(row),
    version,
    updated_at: new Date(),
    deleted_at: null,
  };
  await trx
    .insertInto("items")
    .values({ user_id: userId, id: row.id, ...values })
    .onConflict((oc) => oc.columns(["user_id", "id"]).doUpdateSet(values))
    .execute();
}

/** Rows changed since the cursor, plus the server's copy of every conflict. */
async function readChanges(
  trx: Transaction<Database>,
  userId: string,
  since: number,
  cursor: number,
  conflicts: Conflict[],
): Promise<SyncResult> {
  const conflictIds = (type: Conflict["type"]) =>
    conflicts.filter((c) => c.type === type).map((c) => c.id);

  const locations = await trx
    .selectFrom("locations")
    .selectAll()
    .where("user_id", "=", userId)
    .where((eb) =>
      eb.or([
        eb("version", ">", since),
        eb("id", "=", eb.fn.any(eb.val(conflictIds("location")))),
      ]),
    )
    .orderBy("version")
    .execute();
  const items = await trx
    .selectFrom("items")
    .selectAll()
    .where("user_id", "=", userId)
    .where((eb) =>
      eb.or([
        eb("version", ">", since),
        eb("id", "=", eb.fn.any(eb.val(conflictIds("item")))),
      ]),
    )
    .orderBy("version")
    .execute();

  return {
    cursor,
    locations: locations.map((row) => ({
      ...toLocation(row),
      deleted: row.deleted_at !== null,
    })),
    items: items.map((row) => ({ ...toItem(row), deleted: row.deleted_at !== null })),
    conflicts,
  };
}
