import { createRoute, z } from "@hono/zod-openapi";
import type { Db } from "../db";
import {
  createItem,
  deleteItem,
  getItem,
  listItems,
  updateItem,
} from "../services/items";
import { createRouter } from "./router";
import {
  commonErrors,
  errorSchema,
  idParams,
  idSchema,
  json,
  jsonBody,
  security,
} from "./shared";

// Postgres integers stop at 2^31 - 1. A home doesn't need a million of anything.
const countSchema = z.int().min(0).max(1_000_000);

const fields = {
  locationId: idSchema,
  name: z.string().trim().min(1).max(200),
  barcode: z
    .string()
    .regex(/^[0-9A-Za-z-]{1,64}$/, "Use up to 64 letters, digits or dashes")
    .nullable(),
  quantity: countSchema,
  lowStockThreshold: countSchema.nullable(),
  expiresOn: z.iso.date().nullable(),
};

export const itemFieldsSchema = z.object({
  ...fields,
  barcode: fields.barcode.default(null),
  quantity: fields.quantity.default(1),
  lowStockThreshold: fields.lowStockThreshold.default(null),
  expiresOn: fields.expiresOn.default(null),
});

export const itemSchema = z
  .object({
    id: idSchema,
    locationId: z.uuid(),
    name: z.string().openapi({ example: "Chopped tomatoes" }),
    barcode: z.string().nullable().openapi({ example: "3017620422003" }),
    quantity: z.int(),
    lowStockThreshold: z.int().nullable().openapi({
      description: "Running low at or below this quantity. Null turns the warning off.",
    }),
    expiresOn: z.iso.date().nullable(),
    version: z.int(),
    createdAt: z.iso.datetime(),
    updatedAt: z.iso.datetime(),
  })
  .openapi("Item");

const list = createRoute({
  method: "get",
  path: "/",
  summary: "List or search items",
  security,
  request: {
    query: z.object({
      locationId: z.uuid().optional(),
      search: z.string().trim().min(1).max(200).optional().openapi({
        description: "Part of the name, or a whole barcode",
      }),
      expiringBy: z.iso.date().optional().openapi({
        description:
          "Items that expire on or before this date, including expired ones. The device works out the date, because only it knows the user's time zone.",
      }),
      runningLow: z.enum(["true", "false"]).optional(),
    }),
  },
  responses: {
    200: json(z.object({ items: z.array(itemSchema) }), "Items, soonest expiry first"),
    ...commonErrors,
  },
});

const create = createRoute({
  method: "post",
  path: "/",
  summary: "Add an item",
  security,
  request: { body: jsonBody(itemFieldsSchema.extend({ id: idSchema.optional() })) },
  responses: {
    201: json(itemSchema, "The new item"),
    409: json(errorSchema, "The id is already in use"),
    422: json(errorSchema, "The location does not exist"),
    ...commonErrors,
  },
});

const get = createRoute({
  method: "get",
  path: "/{id}",
  summary: "Get an item",
  security,
  request: { params: idParams },
  responses: {
    200: json(itemSchema, "The item"),
    404: json(errorSchema, "No such item"),
    ...commonErrors,
  },
});

const update = createRoute({
  method: "patch",
  path: "/{id}",
  summary: "Change some of an item's fields",
  security,
  request: { params: idParams, body: jsonBody(z.object(fields).partial()) },
  responses: {
    200: json(itemSchema, "The changed item"),
    404: json(errorSchema, "No such item"),
    422: json(errorSchema, "The location does not exist"),
    ...commonErrors,
  },
});

const remove = createRoute({
  method: "delete",
  path: "/{id}",
  summary: "Delete an item",
  security,
  request: { params: idParams },
  responses: {
    204: { description: "Deleted" },
    404: json(errorSchema, "No such item"),
    ...commonErrors,
  },
});

export const itemRoutes = (db: Db) =>
  createRouter()
    .openapi(list, async (c) => {
      const { runningLow, ...filters } = c.req.valid("query");
      const items = await listItems(db, c.var.userId, {
        ...filters,
        runningLow: runningLow === "true",
      });
      return c.json({ items }, 200);
    })
    .openapi(create, async (c) =>
      c.json(await createItem(db, c.var.userId, c.req.valid("json")), 201),
    )
    .openapi(get, async (c) =>
      c.json(await getItem(db, c.var.userId, c.req.valid("param").id), 200),
    )
    .openapi(update, async (c) =>
      c.json(
        await updateItem(db, c.var.userId, c.req.valid("param").id, c.req.valid("json")),
        200,
      ),
    )
    .openapi(remove, async (c) => {
      await deleteItem(db, c.var.userId, c.req.valid("param").id);
      return c.body(null, 204);
    });
