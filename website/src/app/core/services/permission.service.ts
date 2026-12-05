import {inject, Injectable} from "@angular/core";
import {AuthService} from "../api-services/auth.service";
import {jwtDecode} from "jwt-decode";
import {JwtPayload} from "../models/jwtPayload.model";
import {Permissions} from "../config/permissions";

@Injectable({providedIn: 'root'})
export class PermissionService {
  private authService = inject(AuthService);


  getJwt(): JwtPayload | undefined {
    this.authService.authStateRevision?.();
    const jwt = this.authService.getJwtTokenFromLocalStorage();
    if (jwt) {
      try {
        return jwtDecode<JwtPayload>(jwt);
      } catch {
        return undefined;
      }
    }
    return undefined;
  }

  getPermissions(jwt: JwtPayload): Permissions[] {
    const permissions = jwt.permissions ?? [];
    return permissions
      .filter((permission): permission is keyof typeof Permissions =>
        Object.prototype.hasOwnProperty.call(Permissions, permission)
      )
      .map(permission => Permissions[permission]);
  }

  hasAnyOf(permissions: Permissions[]): boolean {
    if (permissions.length === 0) {
      throw new Error("Permissions list is empty");
    }

    const jwt = this.getJwt();
    if (jwt === undefined || !this.isIssuedBeforeNow(jwt)) {
      return false;
    }

    if (!this.isValid(jwt) && !this.hasActiveRefreshSession()) {
      return false;
    }

    const userPermissions = this.getPermissions(jwt);
    return permissions.some(permission => userPermissions.includes(permission));
  }

  isAuthenticated(): boolean {
    const jwt = this.getJwt();
    if (jwt !== undefined) {
      if (!this.isIssuedBeforeNow(jwt)) {
        return false;
      }
      if (this.isValid(jwt)) {
        return true;
      }
    }
    return this.hasActiveRefreshSession();
  }

  isValid(jwt: JwtPayload): boolean {
    const now = Date.now();
    const expiration = jwt.exp * 1000;
    const isExpired = now >= expiration;
    return !isExpired && this.isIssuedBeforeNow(jwt);
  }

  private isIssuedBeforeNow(jwt: JwtPayload): boolean {
    const now = Date.now();
    const issued = (jwt.iat ?? 0) * 1000;
    return issued <= now + 60_000;
  }

  private hasActiveRefreshSession(): boolean {
    this.authService.authStateRevision?.();
    return typeof this.authService.hasValidRefreshToken === 'function' && this.authService.hasValidRefreshToken();
  }

}
