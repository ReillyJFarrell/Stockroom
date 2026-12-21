import type { Db } from "../db";

/** Users are created the first time they call the API with a valid token. */
export async function findOrCreateUser(db: Db, authSubject: string): Promise<string> {
  const find = () =>
    db
      .selectFrom("users")
      .select("id")
      .where("auth_subject", "=", authSubject)
      .executeTakeFirst();

  const existing = await find();
  if (existing) return existing.id;

  // Two first requests can race, so the loser reads the winner's row.
  const created = await db
    .insertInto("users")
    .values({ auth_subject: authSubject })
    .onConflict((oc) => oc.column("auth_subject").doNothing())
    .returning("id")
    .executeTakeFirst();
  const user = created ?? (await find());
  if (!user) throw new Error("User disappeared while being created");
  return user.id;
}
