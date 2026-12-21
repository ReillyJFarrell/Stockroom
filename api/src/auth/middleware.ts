import { createMiddleware } from "hono/factory";
import { errors } from "jose";
import type { Db } from "../db";
import { ApiError } from "../errors";
import { findOrCreateUser } from "../services/users";
import type { VerifyToken } from "./tokens";

export interface AuthEnv {
  Variables: { userId: string };
}

/**
 * Tells a bad token apart from a failure to fetch the signing keys. A 401 for
 * the second kind would make the app sign the user out during an Auth0 outage.
 */
function isBadToken(error: unknown): boolean {
  return (
    error instanceof errors.JOSEError &&
    !(error instanceof errors.JWKSTimeout) &&
    !(error instanceof errors.JWKSInvalid) &&
    // jose throws the plain base class when the key endpoint answers with an error.
    error.code !== errors.JOSEError.code
  );
}

export function requireUser(db: Db, verifyToken: VerifyToken) {
  return createMiddleware<AuthEnv>(async (c, next) => {
    const token = c.req.header("Authorization")?.match(/^Bearer (\S+)$/i)?.[1];
    if (!token) throw new ApiError(401, "unauthorized", "Sign in to continue");

    let subject: string;
    try {
      subject = await verifyToken(token);
    } catch (error) {
      if (!isBadToken(error)) throw error;
      throw new ApiError(401, "unauthorized", "Your sign-in is not valid or has expired");
    }

    c.set("userId", await findOrCreateUser(db, subject));
    await next();
  });
}
