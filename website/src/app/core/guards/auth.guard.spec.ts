import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, provideRouter, Router, RouterStateSnapshot, UrlTree } from '@angular/router';
import { firstValueFrom, isObservable, of, throwError } from 'rxjs';
import { isAuthenticatedGuard, isPermittedGuard } from './auth.guard';
import { AuthService } from '../api-services/auth.service';
import { PermissionService } from '../services/permission.service';
import { Permissions } from '../config/permissions';

function buildRoute(data: Record<string, unknown> = {}): ActivatedRouteSnapshot {
  const snapshot = { data } as unknown as ActivatedRouteSnapshot;
  (snapshot as { pathFromRoot: ActivatedRouteSnapshot[] }).pathFromRoot = [snapshot];
  return snapshot;
}

describe('auth.guard', () => {
  let authServiceMock: {
    hasValidAccessToken: ReturnType<typeof vi.fn>;
    hasValidRefreshToken: ReturnType<typeof vi.fn>;
    refreshTokens: ReturnType<typeof vi.fn>;
    navigate: ReturnType<typeof vi.fn>;
  };
  let permissionServiceMock: {
    hasAnyOf: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    authServiceMock = {
      hasValidAccessToken: vi.fn(),
      hasValidRefreshToken: vi.fn(),
      refreshTokens: vi.fn(),
      navigate: vi.fn()
    };
    permissionServiceMock = {
      hasAnyOf: vi.fn()
    };

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: authServiceMock },
        { provide: PermissionService, useValue: permissionServiceMock }
      ]
    });
  });

  describe('isAuthenticatedGuard', () => {
    it('should return true synchronously when access token is valid', () => {
      authServiceMock.hasValidAccessToken.mockReturnValue(true);

      const result = TestBed.runInInjectionContext(() =>
        isAuthenticatedGuard(buildRoute(), {} as RouterStateSnapshot)
      );

      expect(result).toBe(true);
    });

    it('should refresh tokens and resolve to true when access token is expired and refresh token is valid', async () => {
      authServiceMock.hasValidAccessToken.mockReturnValue(false);
      authServiceMock.hasValidRefreshToken.mockReturnValue(true);
      authServiceMock.refreshTokens.mockReturnValue(
        of({ username: 'alice', accessToken: 'new-access', refreshToken: 'new-refresh' })
      );

      const result = TestBed.runInInjectionContext(() =>
        isAuthenticatedGuard(buildRoute(), {} as RouterStateSnapshot)
      );

      expect(isObservable(result)).toBe(true);
      await expect(firstValueFrom(result as import('rxjs').Observable<boolean | UrlTree>)).resolves.toBe(true);
    });

    it('should redirect to unauthenticatedRedirect UrlTree when refresh fails', async () => {
      authServiceMock.hasValidAccessToken.mockReturnValue(false);
      authServiceMock.hasValidRefreshToken.mockReturnValue(true);
      authServiceMock.refreshTokens.mockReturnValue(throwError(() => new Error('revoked')));

      const router = TestBed.inject(Router);
      const result = TestBed.runInInjectionContext(() =>
        isAuthenticatedGuard(buildRoute({ unauthenticatedRedirect: '/login' }), {} as RouterStateSnapshot)
      );

      const resolved = await firstValueFrom(result as import('rxjs').Observable<boolean | UrlTree>);
      expect(router.serializeUrl(resolved as UrlTree)).toBe('/login');
    });
  });

  describe('isPermittedGuard', () => {
    it('should refresh tokens first and then evaluate permissions when access token is expired', async () => {
      authServiceMock.hasValidAccessToken.mockReturnValue(false);
      authServiceMock.hasValidRefreshToken.mockReturnValue(true);
      authServiceMock.refreshTokens.mockReturnValue(
        of({ username: 'alice', accessToken: 'new-access', refreshToken: 'new-refresh' })
      );
      permissionServiceMock.hasAnyOf.mockReturnValue(true);

      const result = TestBed.runInInjectionContext(() =>
        isPermittedGuard(buildRoute({ permissions: [Permissions.CHESS_SERVICE] }), {} as RouterStateSnapshot)
      );

      await expect(firstValueFrom(result as import('rxjs').Observable<boolean>)).resolves.toBe(true);
      expect(permissionServiceMock.hasAnyOf).toHaveBeenCalledWith([Permissions.CHESS_SERVICE]);
    });
  });
});
