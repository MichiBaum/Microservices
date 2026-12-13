import {ActivatedRouteSnapshot, CanActivateFn, Router, UrlTree} from '@angular/router';
import {inject} from "@angular/core";
import {catchError, map, Observable, of} from "rxjs";
import {AuthService} from "../api-services/auth.service";
import {PermissionService} from "../services/permission.service";

function resolveUnauthenticatedRedirect(
  route: ActivatedRouteSnapshot,
  authService: AuthService,
  router: Router
): boolean | UrlTree {
  const redirect: string | undefined = route.pathFromRoot
    .map(snapshot => snapshot.data['unauthenticatedRedirect'])
    .reverse()
    .find(value => !!value);

  if (redirect) {
    return router.parseUrl(redirect);
  }

  authService.navigate();
  return false;
}

/**
 * A guard function used to determine if a route can be activated based on the user's authentication status.
 *
 * If the short-lived access token is expired while a valid refresh token exists, refreshes tokens before
 * completing route evaluation.
 */
export const isAuthenticatedGuard: CanActivateFn = (
  route: ActivatedRouteSnapshot
): boolean | UrlTree | Observable<boolean | UrlTree> => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (authService.hasValidAccessToken()) {
    return true;
  }

  if (authService.hasValidRefreshToken()) {
    return authService.refreshTokens().pipe(
      map(res => !!res.accessToken || resolveUnauthenticatedRedirect(route, authService, router)),
      catchError(() => of(resolveUnauthenticatedRedirect(route, authService, router)))
    );
  }

  return resolveUnauthenticatedRedirect(route, authService, router);
};

/**
 * Determines whether a route can be activated based on user authentication
 * and required permissions, refreshing an expired access token first if a valid refresh token is available.
 */
export const isPermittedGuard: CanActivateFn = (
  route: ActivatedRouteSnapshot
): boolean | Observable<boolean> => {
  const authService = inject(AuthService);
  const permissionService = inject(PermissionService);
  const requiredPermissions = route.data['permissions'];

  if (authService.hasValidAccessToken()) {
    return permissionService.hasAnyOf(requiredPermissions);
  }

  if (authService.hasValidRefreshToken()) {
    return authService.refreshTokens().pipe(
      map(res => !!res.accessToken && permissionService.hasAnyOf(requiredPermissions)),
      catchError(() => of(false))
    );
  }

  return false;
};
