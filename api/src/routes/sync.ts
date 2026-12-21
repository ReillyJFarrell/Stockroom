import { createRoute, z } from "@hono/zod-openapi";
import type { Db } from "../db";
import { sync } from "../services/sync";
import { itemFieldsSchema, itemSchema } from "./items";
import { locationNameSchema, locationSchema } from "./locations";
import { createRouter } from "./router";
import { commonErrors, idSchema, json, jsonBody, security } from "./shared";

const MAX_ROWS = 500;

const pushedRow = {
  id: idSchema,
  baseVersion: z.int().min(0).openapi({
    description: "The version this device last saw, or 0 for a row it created",
  }),
  deleted: z.boolean().default(false),
};

const syncRoute = createRoute({
  method: "post",
  path: "/",
  summary: "Send offline changes and fetch new ones",
  description:
    "Saves each pushed row unless it changed on the server since the device last saw it. Those rows are listed in `conflicts`, and the server's copy is returned with the other changes. Store `cursor` and send it next time.",
  security,
  request: {
    body: jsonBody(
      z.object({
        cursor: z.int().min(0),
        locations: z
          .array(z.object({ ...pushedRow, name: locationNameSchema }))
          .max(MAX_ROWS)
          .default([]),
        items: z.array(itemFieldsSchema.extend(pushedRow)).max(MAX_ROWS).default([]),
      }),
    ),
  },
  responses: {
    200: json(
      z
        .object({
          cursor: z.int(),
          locations: z.array(locationSchema.extend({ deleted: z.boolean() })),
          items: z.array(itemSchema.extend({ deleted: z.boolean() })),
          conflicts: z.array(
            z.object({
              type: z.enum(["location", "item"]),
              id: z.uuid(),
              reason: z.enum(["stale", "location_not_found", "location_not_empty"]),
            }),
          ),
        })
        .openapi("SyncResult"),
      "Everything that changed since the cursor",
    ),
    ...commonErrors,
  },
});

export const syncRoutes = (db: Db) =>
  createRouter().openapi(syncRoute, async (c) =>
    c.json(await sync(db, c.var.userId, c.req.valid("json")), 200),
  );
