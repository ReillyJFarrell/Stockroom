import { createRemoteJWKSet, type JWTVerifyGetKey, jwtVerify } from "jose";

/** Resolves to the token's subject, or rejects if the token is not valid. */
export type VerifyToken = (token: string) => Promise<string>;

export interface TokenOptions {
  /** The Auth0 tenant URL, with its trailing slash, such as https://example.us.auth0.com/ */
  issuer: string;
  audience: string;
  /** Overrides the issuer's published keys. Used by tests. */
  keys?: JWTVerifyGetKey;
}

export function createTokenVerifier({
  issuer,
  audience,
  keys,
}: TokenOptions): VerifyToken {
  const keySet = keys ?? createRemoteJWKSet(new URL(".well-known/jwks.json", issuer));
  return async (token) => {
    const { payload } = await jwtVerify(token, keySet, {
      issuer,
      audience,
      algorithms: ["RS256"],
      requiredClaims: ["sub", "exp"],
    });
    if (!payload.sub) throw new Error("Token has an empty subject");
    return payload.sub;
  };
}
