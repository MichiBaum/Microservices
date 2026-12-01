import {inject, Injectable} from "@angular/core";
import {AuthService} from "../api-services/auth.service";
import {jwtDecode} from "jwt-decode";
import {JwtPayload} from "../models/jwtPayload.model";
import {Permissions} from "../config/permissions";

@Injectable({providedIn: 'root'})
export class PermissionService {
  private authService = inject(AuthService);


  getJwt(): JwtPayload | undefined {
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
    const permissions = jwt.permissions || [];
    // @ts-ignore
    return permissions.map(permission => Permissions[permission]);
  }

  hasAnyOf(permissions: Permissions[]) {
    if (permissions.length == 0) {
      throw new Error("Permissions list is empty");
    }

    const jwt = this.getJwt();
    if (jwt == undefined) {
      return false;
    }

    if (!this.isValid(jwt)) {
      return false;
    }

    const userPermissions = this.getPermissions(jwt);
    return permissions.some(permission => userPermissions.includes(permission));
  }

  isAuthenticated() {
    const jwt = this.getJwt();
    if (jwt == undefined) {
      return false;
    }
    return this.isValid(jwt);
  }

  isValid(jwt: JwtPayload) {
    const now = Date.now();

    const expiration = jwt.exp * 1000;
    const isExpired = now >= expiration;

    const issued = (jwt.iat ?? 0) * 1000;
    const isIssuedBeforeNow = issued <= now + 60_000;

    return !isExpired && isIssuedBeforeNow;
  }

}
