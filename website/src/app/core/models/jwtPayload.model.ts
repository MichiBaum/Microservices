/**
 * Represents the payload of a JSON Web Token (JWT).
 *
 * @interface JwtPayload
 *
 * @property {string} iss - The issuer of the JWT.
 * @property {string} sub - The subject of the JWT.
 * @property {number} exp - The expiration time of the JWT (in seconds since epoch).
 * @property {number} iat - The issued at time of the JWT (in seconds since epoch).
 * @property {string} [jti] - Optional unique token identifier.
 * @property {string} [token_type] - Optional token type discriminator ('access', 'refresh', 'service').
 * @property {string[]} [permissions] - The permissions granted by an access/service JWT.
 */
export interface JwtPayload {
  iss: string;
  sub: string;
  exp: number;
  iat: number;
  jti?: string;
  token_type?: string;
  iat_ms?: number;
  permissions?: string[];
}
