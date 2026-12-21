import { fileURLToPath } from "node:url";
import { runner } from "node-pg-migrate";

const migrationsDir = fileURLToPath(new URL("../../migrations", import.meta.url));

export async function migrate(databaseUrl: string, direction: "up" | "down" = "up") {
  return runner({
    databaseUrl,
    dir: migrationsDir,
    direction,
    migrationsTable: "migrations",
    count: direction === "up" ? Number.POSITIVE_INFINITY : 1,
    log: () => {},
  });
}
