import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { firstValueFrom } from 'rxjs';
import { ADMIN_COOKIE_ENABLED_KEY, AUTH_JWT_KEY, AuthService, REFRESH_TOKEN_KEY } from './auth.service';
import { RouterNavigationService } from '../services/router-navigation.service';
import { EnvironmentConfig } from '../config/environment.config';
import { HttpErrorHandler } from '../config/http-error-handler.service';
import { UserInfoService } from '../services/user-info.service';

function createJwt(expiresInSeconds = 900, tokenType = 'access', iatMs?: number): string {
  const encode = (value: object) =>
    btoa(JSON.stringify(value)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  const now = Math.floor(Date.now() / 1000);
  const exp = now + expiresInSeconds;
  const payload: Record<string, unknown> = { sub: 'user', iat: now, exp, token_type: tokenType };
  if (iatMs !== undefined) {
    payload['iat_ms'] = iatMs;
  }
  return `${encode({ alg: 'none', typ: 'JWT' })}.${encode(payload)}.signature`;
}

describe('AuthService', () => {
  let service: AuthService;
  let httpMock: HttpTestingController;
  let routerMock: { home: ReturnType<typeof vi.fn>; login: ReturnType<typeof vi.fn> };

  const authCookiePresent = () =>
    document.cookie
      .split(';')
      .some(c => c.trim().startsWith(`${AUTH_JWT_KEY}=`) && c.trim() !== `${AUTH_JWT_KEY}=`);

  beforeEach(() => {
    localStorage.clear();
    routerMock = { home: vi.fn(), login: vi.fn() };

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: RouterNavigationService, useValue: routerMock },
        { provide: EnvironmentConfig, useValue: { authenticationService: () => 'http://auth.test/api' } },
        { provide: HttpErrorHandler, useValue: { handleError: vi.fn() } },
        { provide: UserInfoService, useValue: { success: vi.fn(), error: vi.fn() } }
      ]
    });

    service = TestBed.inject(AuthService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    service.removeAuthCookie();
    localStorage.clear();
  });

  describe('login', () => {
    it('should store both accessToken and refreshToken, emit successLoginEmitter, and navigate home', () => {
      const accessToken = createJwt(900, 'access');
      const refreshToken = createJwt(86400, 'refresh');
      const loginEmitted = vi.fn();
      service.successLoginEmitter.subscribe(loginEmitted);

      service.login('alice', 'SecretPass123!', {
        matcher: () => false,
        summary: 'err',
        details: 'err'
      });

      const req = httpMock.expectOne('http://auth.test/api/basic-authentication/authenticate');
      expect(req.request.method).toBe('POST');
      req.flush({ username: 'alice', accessToken, refreshToken });

      expect(localStorage.getItem(AUTH_JWT_KEY)).toBe(accessToken);
      expect(localStorage.getItem(REFRESH_TOKEN_KEY)).toBe(refreshToken);
      expect(service.isAuthenticated()).toBe(true);
      expect(loginEmitted).toHaveBeenCalledTimes(1);
      expect(routerMock.home).toHaveBeenCalledTimes(1);
    });
  });

  describe('changePassword', () => {
    it('should POST current and new password to the change-password endpoint', () => {
      let completed = false;
      service.changePassword('OldPassword123!', 'NewSecurePassword456!').subscribe({ complete: () => (completed = true) });

      const req = httpMock.expectOne('http://auth.test/api/basic-authentication/change-password');
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ currentPassword: 'OldPassword123!', newPassword: 'NewSecurePassword456!' });
      req.flush(null, { status: 204, statusText: 'No Content' });

      expect(completed).toBe(true);
    });
  });

  describe('refreshTokens', () => {
    it('should deduplicate concurrent refresh calls into a single HTTP request and rotate stored tokens', () => {
      const initialRefresh = createJwt(86400, 'refresh', 1000);
      const rotatedAccess = createJwt(900, 'access');
      const rotatedRefresh = createJwt(86400, 'refresh', 2000);
      localStorage.setItem(REFRESH_TOKEN_KEY, initialRefresh);

      const results: string[] = [];
      service.refreshTokens().subscribe(res => results.push(res.accessToken));
      service.refreshTokens().subscribe(res => results.push(res.accessToken));

      const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ refreshToken: initialRefresh });
      req.flush({ username: 'user', accessToken: rotatedAccess, refreshToken: rotatedRefresh });

      expect(results).toEqual([rotatedAccess, rotatedAccess]);
      expect(localStorage.getItem(AUTH_JWT_KEY)).toBe(rotatedAccess);
      expect(localStorage.getItem(REFRESH_TOKEN_KEY)).toBe(rotatedRefresh);
    });

    it('should never overwrite a newer sibling-tab refresh token with an out-of-order older response', () => {
      const initialRefresh = createJwt(86400, 'refresh', 1000);
      const newerSiblingAccess = createJwt(900, 'access');
      const newerSiblingRefresh = createJwt(86400, 'refresh', 3000);
      const delayedStaleAccess = createJwt(900, 'access');
      const delayedStaleRefresh = createJwt(86400, 'refresh', 2000);

      localStorage.setItem(REFRESH_TOKEN_KEY, initialRefresh);

      let emittedAccess = '';
      service.refreshTokens().subscribe(res => (emittedAccess = res.accessToken));

      const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
      // Simulate sibling tab completing a newer rotation while this HTTP response was in flight
      localStorage.setItem(AUTH_JWT_KEY, newerSiblingAccess);
      localStorage.setItem(REFRESH_TOKEN_KEY, newerSiblingRefresh);

      req.flush({ username: 'user', accessToken: delayedStaleAccess, refreshToken: delayedStaleRefresh });

      expect(localStorage.getItem(REFRESH_TOKEN_KEY)).toBe(newerSiblingRefresh);
      expect(localStorage.getItem(AUTH_JWT_KEY)).toBe(newerSiblingAccess);
      expect(emittedAccess).toBe(newerSiblingAccess);
    });

    it('should reuse tokens rotated by a sibling tab while waiting for Web Lock without firing a second HTTP request', async () => {
      const initialRefresh = createJwt(86400, 'refresh', 1000);
      const siblingAccess = createJwt(900, 'access');
      const siblingRefresh = createJwt(86400, 'refresh', 2000);
      localStorage.setItem(REFRESH_TOKEN_KEY, initialRefresh);

      const originalLocks = navigator.locks;
      Object.defineProperty(navigator, 'locks', {
        configurable: true,
        value: {
          request: (_name: string, callback: () => Promise<unknown>) => {
            // Simulate sibling tab rotating tokens before this tab acquires the lock
            localStorage.setItem(AUTH_JWT_KEY, siblingAccess);
            localStorage.setItem(REFRESH_TOKEN_KEY, siblingRefresh);
            return callback();
          }
        }
      });

      try {
        const result = await firstValueFrom(service.refreshTokens());
        httpMock.expectNone('http://auth.test/api/auth/refresh');
        expect(result.accessToken).toBe(siblingAccess);
        expect(result.refreshToken).toBe(siblingRefresh);
      } finally {
        Object.defineProperty(navigator, 'locks', { configurable: true, value: originalLocks });
      }
    });

    it('should update the admin Authentication cookie automatically when admin cookie mode was enabled', () => {
      const initialAccess = createJwt(900, 'access');
      const initialRefresh = createJwt(86400, 'refresh', 1000);
      const rotatedAccess = createJwt(900, 'access');
      const rotatedRefresh = createJwt(86400, 'refresh', 2000);

      localStorage.setItem(AUTH_JWT_KEY, initialAccess);
      localStorage.setItem(REFRESH_TOKEN_KEY, initialRefresh);
      service.setJwtAsCookie();
      expect(localStorage.getItem(ADMIN_COOKIE_ENABLED_KEY)).toBe('true');

      service.refreshTokens().subscribe();
      const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
      req.flush({ username: 'user', accessToken: rotatedAccess, refreshToken: rotatedRefresh });

      expect(document.cookie).toContain(`${AUTH_JWT_KEY}=${rotatedAccess}`);
    });

    it('should clear local tokens on 401 response from refresh endpoint', () => {
      localStorage.setItem(AUTH_JWT_KEY, createJwt(-60, 'access'));
      localStorage.setItem(REFRESH_TOKEN_KEY, createJwt(86400, 'refresh'));

      let receivedError: HttpErrorResponse | undefined;
      service.refreshTokens().subscribe({
        error: err => (receivedError = err)
      });

      const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
      req.flush(null, { status: 401, statusText: 'Unauthorized' });

      expect(receivedError?.status).toBe(401);
      expect(localStorage.getItem(AUTH_JWT_KEY)).toBeNull();
      expect(localStorage.getItem(REFRESH_TOKEN_KEY)).toBeNull();
      expect(service.isAuthenticated()).toBe(false);
    });

    it('should preserve refreshToken in localStorage on transient 503 failure', () => {
      const validRefresh = createJwt(86400, 'refresh');
      localStorage.setItem(REFRESH_TOKEN_KEY, validRefresh);

      let receivedError: HttpErrorResponse | undefined;
      service.refreshTokens().subscribe({
        error: err => (receivedError = err)
      });

      const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
      req.flush(null, { status: 503, statusText: 'Service Unavailable' });

      expect(receivedError?.status).toBe(503);
      expect(localStorage.getItem(REFRESH_TOKEN_KEY)).toBe(validRefresh);
    });
  });

  describe('initializeSession', () => {
    it('should silently refresh tokens instead of logging out when access token is expired and refresh token is valid', () => {
      const validRefresh = createJwt(86400, 'refresh', 1000);
      const freshAccess = createJwt(900, 'access');
      const freshRefresh = createJwt(86400, 'refresh', 2000);

      localStorage.setItem(AUTH_JWT_KEY, createJwt(-30, 'access'));
      localStorage.setItem(REFRESH_TOKEN_KEY, validRefresh);

      service.initializeSession();

      const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
      req.flush({ username: 'user', accessToken: freshAccess, refreshToken: freshRefresh });

      expect(localStorage.getItem(AUTH_JWT_KEY)).toBe(freshAccess);
      expect(routerMock.home).not.toHaveBeenCalled();
    });

    it('should clear expired session when access token is expired and no valid refresh token exists', () => {
      localStorage.setItem(AUTH_JWT_KEY, createJwt(-30, 'access'));

      service.initializeSession();

      expect(localStorage.getItem(AUTH_JWT_KEY)).toBeNull();
      expect(service.isAuthenticated()).toBe(false);
    });
  });

  describe('openExternalWithAuthCookie', () => {
    it('should open tab synchronously during click, refresh expired access token, set cookie, clear opener, and assign location.href', () => {
      const validRefresh = createJwt(86400, 'refresh', 1000);
      const freshAccess = createJwt(900, 'access');
      const freshRefresh = createJwt(86400, 'refresh', 2000);
      localStorage.setItem(AUTH_JWT_KEY, createJwt(-30, 'access'));
      localStorage.setItem(REFRESH_TOKEN_KEY, validRefresh);

      const fakePopup = { opener: window, location: { href: 'about:blank' }, close: vi.fn() } as unknown as Window;
      const openSpy = vi.spyOn(window, 'open').mockReturnValue(fakePopup);

      try {
        service.openExternalWithAuthCookie('https://grafana.michibaum.ch');
        expect(openSpy).toHaveBeenCalledWith('about:blank', '_blank');

        const req = httpMock.expectOne('http://auth.test/api/auth/refresh');
        req.flush({ username: 'user', accessToken: freshAccess, refreshToken: freshRefresh });

        expect(document.cookie).toContain(`${AUTH_JWT_KEY}=${freshAccess}`);
        expect(fakePopup.opener).toBeNull();
        expect(fakePopup.location.href).toBe('https://grafana.michibaum.ch');
      } finally {
        openSpy.mockRestore();
      }
    });

    it('should still set Authentication cookie and clear opener when Web Lock reuses tokens rotated by a sibling tab', async () => {
      const initialRefresh = createJwt(86400, 'refresh', 1000);
      const siblingAccess = createJwt(900, 'access');
      const siblingRefresh = createJwt(86400, 'refresh', 2000);
      localStorage.setItem(AUTH_JWT_KEY, createJwt(-30, 'access'));
      localStorage.setItem(REFRESH_TOKEN_KEY, initialRefresh);

      const originalLocks = navigator.locks;
      let lockPromise: Promise<unknown> | undefined;
      Object.defineProperty(navigator, 'locks', {
        configurable: true,
        value: {
          request: (_name: string, callback: () => Promise<unknown>) => {
            localStorage.setItem(AUTH_JWT_KEY, siblingAccess);
            localStorage.setItem(REFRESH_TOKEN_KEY, siblingRefresh);
            lockPromise = callback();
            return lockPromise;
          }
        }
      });

      const fakePopup = { opener: window, location: { href: 'about:blank' }, close: vi.fn() } as unknown as Window;
      const openSpy = vi.spyOn(window, 'open').mockReturnValue(fakePopup);

      try {
        service.openExternalWithAuthCookie('https://grafana.michibaum.ch');
        await lockPromise;
        httpMock.expectNone('http://auth.test/api/auth/refresh');

        expect(document.cookie).toContain(`${AUTH_JWT_KEY}=${siblingAccess}`);
        expect(fakePopup.opener).toBeNull();
        expect(fakePopup.location.href).toBe('https://grafana.michibaum.ch');
      } finally {
        openSpy.mockRestore();
        Object.defineProperty(navigator, 'locks', { configurable: true, value: originalLocks });
      }
    });
  });

  describe('authStateRevision & cookie attributes', () => {
    it('should increment authStateRevision on login, refresh, storage event, and logout', () => {
      const initialRevision = service.authStateRevision();
      const accessToken = createJwt(900, 'access');
      const refreshToken = createJwt(86400, 'refresh', 1000);

      service.login('alice', 'SecretPass123!', {
        matcher: () => false,
        summary: 'err',
        details: 'err'
      });
      httpMock.expectOne('http://auth.test/api/basic-authentication/authenticate')
        .flush({ username: 'alice', accessToken, refreshToken });
      const afterLoginRevision = service.authStateRevision();
      expect(afterLoginRevision).toBeGreaterThan(initialRevision);

      window.dispatchEvent(new StorageEvent('storage', { key: AUTH_JWT_KEY, newValue: accessToken }));
      const afterStorageRevision = service.authStateRevision();
      expect(afterStorageRevision).toBeGreaterThan(afterLoginRevision);

      service.logout(false);
      httpMock.expectOne('http://auth.test/api/auth/logout')
        .flush(null, { status: 204, statusText: 'No Content' });
      expect(service.authStateRevision()).toBeGreaterThan(afterStorageRevision);
    });

    it('should omit invalid domain attribute when setting auth cookie on localhost', () => {
      localStorage.setItem(AUTH_JWT_KEY, createJwt(900, 'access'));
      const cookieSpy = vi.spyOn(Document.prototype, 'cookie', 'set');

      try {
        service.setJwtAsCookie();
        expect(cookieSpy).toHaveBeenCalledTimes(1);
        const rawCookieHeader = cookieSpy.mock.calls[0][0];
        expect(rawCookieHeader).toContain(`${AUTH_JWT_KEY}=`);
        expect(rawCookieHeader).not.toContain('domain=');
      } finally {
        cookieSpy.mockRestore();
      }
    });
  });

  describe('logout', () => {
    beforeEach(() => {
      localStorage.setItem(AUTH_JWT_KEY, createJwt());
      service.setJwtAsCookie();
    });

    it('should seed a JWT in localStorage and in the auth cookie (test precondition)', () => {
      expect(service.getJwtTokenFromLocalStorage()).not.toBeNull();
      expect(authCookiePresent()).toBe(true);
    });

    it('should remove stored tokens and the auth cookie, emit logoutEmitter and not redirect home when navigate=false', () => {
      const emitted = vi.fn();
      service.logoutEmitter.subscribe(emitted);

      service.logout(false);

      expect(localStorage.getItem(AUTH_JWT_KEY)).toBeNull();
      expect(localStorage.getItem(ADMIN_COOKIE_ENABLED_KEY)).toBeNull();
      expect(service.isAuthenticated()).toBe(false);
      expect(authCookiePresent()).toBe(false);
      expect(emitted).toHaveBeenCalledTimes(1);
      expect(routerMock.home).not.toHaveBeenCalled();
    });

    it('should POST refreshToken to /auth/logout when a refresh token is present and redirect home by default', () => {
      const refreshToken = createJwt(86400, 'refresh');
      localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken);

      service.logout();

      const req = httpMock.expectOne('http://auth.test/api/auth/logout');
      expect(req.request.method).toBe('POST');
      expect(req.request.body).toEqual({ refreshToken });
      req.flush(null, { status: 204, statusText: 'No Content' });

      expect(localStorage.getItem(AUTH_JWT_KEY)).toBeNull();
      expect(localStorage.getItem(REFRESH_TOKEN_KEY)).toBeNull();
      expect(authCookiePresent()).toBe(false);
      expect(routerMock.home).toHaveBeenCalledTimes(1);
    });
  });
});
