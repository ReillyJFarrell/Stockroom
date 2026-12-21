import { type ColumnType, type Generated, Kysely, PostgresDialect } from "kysely";
import pg from "pg";

/** Assigned by the database unless a query sets it. */
type Timestamp = ColumnType<Date, Date | undefined, Date>;

export interface UsersTable {
  id: Generated<string>;
  auth_subject: string;
  sync_version: Generated<number>;
  created_at: Timestamp;
}

export interface LocationsTable {
  user_id: string;
  id: string;
  name: string;
  version: number;
  created_at: Timestamp;
  updated_at: Timestamp;
  deleted_at: Date | null;
}

export interface ItemsTable {
  user_id: string;
  id: string;
  location_id: string;
  name: string;
  barcode: string | null;
  quantity: number;
  low_stock_threshold: number | null;
  /** A calendar date, YYYY-MM-DD. It has no time zone. */
  expires_on: string | null;
  version: number;
  created_at: Timestamp;
  updated_at: Timestamp;
  deleted_at: Date | null;
}

export interface Database {
  users: UsersTable;
  locations: LocationsTable;
  items: ItemsTable;
}

export type Db = Kysely<Database>;

// By default pg turns DATE into a local-time Date, which can shift the day, and
// BIGINT into a string. Versions stay far below 2^53.
const parsers: Record<number, (value: string) => unknown> = {
  [pg.types.builtins.DATE]: (value) => value,
  [pg.types.builtins.INT8]: Number,
};

export function createDb(connectionString: string, maxConnections = 10): Db {
  const pool = new pg.Pool({
    connectionString,
    max: maxConnections,
    types: {
      getTypeParser: ((oid: number, format?: "text" | "binary") =>
        parsers[oid] ??
        pg.types.getTypeParser(oid, format as "text")) as typeof pg.types.getTypeParser,
    },
  });
  // Without a listener, a dropped idle connection would crash the process.
  pool.on("error", (error) => console.error("Idle database connection failed", error));
  return new Kysely<Database>({ dialect: new PostgresDialect({ pool }) });
}
