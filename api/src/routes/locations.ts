import { createRoute, z } from "@hono/zod-openapi";
import type { Db } from "../db";
import {
  createLocation,
  deleteLocation,
  listLocations,
  renameLocation,
} from "../services/locations";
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

export const locationNameSchema = z.string().trim().min(1).max(100);

export const locationSchema = z
  .object({
    id: idSchema,
    name: z.string().openapi({ example: "Pantry" }),
    version: z.int(),
    createdAt: z.iso.datetime(),
    updatedAt: z.iso.datetime(),
  })
  .openapi("Location");

const list = createRoute({
  method: "get",
  path: "/",
  summary: "List locations",
  security,
  responses: {
    200: json(z.object({ locations: z.array(locationSchema) }), "Locations, by name"),
    ...commonErrors,
  },
});

const create = createRoute({
  method: "post",
  path: "/",
  summary: "Add a location",
  security,
  request: {
    body: jsonBody(z.object({ id: idSchema.optional(), name: locationNameSchema })),
  },
  responses: {
    201: json(locationSchema, "The new location"),
    409: json(errorSchema, "The id is already in use"),
    ...commonErrors,
  },
});

const rename = createRoute({
  method: "patch",
  path: "/{id}",
  summary: "Rename a location",
  security,
  request: { params: idParams, body: jsonBody(z.object({ name: locationNameSchema })) },
  responses: {
    200: json(locationSchema, "The renamed location"),
    404: json(errorSchema, "No such location"),
    ...commonErrors,
  },
});

const remove = createRoute({
  method: "delete",
  path: "/{id}",
  summary: "Delete an empty location",
  security,
  request: { params: idParams },
  responses: {
    204: { description: "Deleted" },
    404: json(errorSchema, "No such location"),
    409: json(errorSchema, "The location still holds items"),
    ...commonErrors,
  },
});

export const locationRoutes = (db: Db) =>
  createRouter()
    .openapi(list, async (c) =>
      c.json({ locations: await listLocations(db, c.var.userId) }, 200),
    )
    .openapi(create, async (c) =>
      c.json(await createLocation(db, c.var.userId, c.req.valid("json")), 201),
    )
    .openapi(rename, async (c) => {
      const { name } = c.req.valid("json");
      return c.json(
        await renameLocation(db, c.var.userId, c.req.valid("param").id, name),
        200,
      );
    })
    .openapi(remove, async (c) => {
      await deleteLocation(db, c.var.userId, c.req.valid("param").id);
      return c.body(null, 204);
    });
