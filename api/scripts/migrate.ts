import { migrate } from "../src/db/migrate";

const databaseUrl = process.env.DATABASE_URL;
if (!databaseUrl) throw new Error("Set DATABASE_URL first");

const applied = await migrate(databaseUrl);
console.log(
  applied.length ? applied.map((m) => `Applied ${m.name}`).join("\n") : "Up to date",
);
