import type { Transaction } from "kysely";
import type { Database, Db } from "../db";

/**
 * Runs a user's write in a transaction with the version to stamp on every row it
 * changes.
 *
 * Bumping the counter locks the user's row until commit, so one user's writes
 * happen one at a time and versions become visible in order. A plain sequence
 * could commit version 8 before 7, and a device that synced in between would
 * never see 7.
 */
export function writeAsUser<T>(
  db: Db,
  userId: string,
  write: (trx: Transaction<Database>, version: number) => Promise<T>,
): Promise<T> {
  return db.transaction().execute(async (trx) => {
    const { sync_version } = await trx
      .updateTable("users")
      .set((eb) => ({ sync_version: eb("sync_version", "+", 1) }))
      .where("id", "=", userId)
      .returning("sync_version")
      .executeTakeFirstOrThrow();
    return write(trx, sync_version);
  });
}
