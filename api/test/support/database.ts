import { randomUUID } from "node:crypto";
import pg from "pg";
import type { TestProject } from "vitest/node";
import { migrate } from "../../src/db/migrate";

declare module "vitest" {
  export interface ProvidedContext {
    databaseUrl: string;
  }
}

/** Gives each test run its own freshly migrated database, then drops it. */
export default async function setup(project: TestProject) {
  const adminUrl =
    process.env.TEST_DATABASE_URL ??
    "postgres://stockroom:stockroom@localhost:5432/postgres";
  const name = `stockroom_test_${randomUUID().replaceAll("-", "")}`;

  const admin = new pg.Client({ connectionString: adminUrl });
  await admin.connect();
  await admin.query(`CREATE DATABASE ${name}`);

  const url = new URL(adminUrl);
  url.pathname = `/${name}`;
  await migrate(url.href);
  project.provide("databaseUrl", url.href);

  return async () => {
    await admin.query(`DROP DATABASE ${name} WITH (FORCE)`);
    await admin.end();
  };
}
