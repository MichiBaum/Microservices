import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { authJwtInterceptor } from './auth-jwt.interceptor';
import { AUTH_JWT_KEY, REFRESH_TOKEN_KEY } from '../api-services/auth.service';
import { RouterNavigationService } from '../services/router-navigation.service';
import { EnvironmentConfig } from '../config/environment.config';
import { HttpErrorHandler } from '../config/http-error-handler.service';
import { UserInfoService } from '../services/user-info.service';

function createJwt(expiresInSeconds = 900, tokenType = 'access'): string {
  const encode = (value: object) =>
    btoa(JSON.stringify(value)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  const now = Math.floor(Date.now() / 1000);
  const exp = now + expiresInSeconds;
  return `${encode({ alg: 'none', typ: 'JWT' })}.${encode({ sub: 'user', iat: now, exp, token_type: tokenType })}.signature`;
}

describe('authJwtInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authJwtInterceptor])),
        provideHttpClientTesting(),
        { provide: RouterNavigationService, useValue: { home: vi.fn(), login: vi.fn() } },
        { provide: EnvironmentConfig, useValue: { authenticationService: () => 'http://auth.test/api' } },
        { provide: HttpErrorHandler, useValue: { handleError: vi.fn() } },
        { provide: UserInfoService, useValue: { success: vi.fn(), error: vi.fn() } }
      ]
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  it('should attach Bearer header when a valid access token is present', () => {
    const accessToken = createJwt(900);
    localStorage.setItem(AUTH_JWT_KEY, accessToken);

    http.get('http://api.test/profile').subscribe();

    const req = httpMock.expectOne('http://api.test/profile');
    expect(req.request.headers.get('Authorization')).toBe(`Bearer ${accessToken}`);
    req.flush({});
  });

  it('should proactively refresh an expired access token before sending the outgoing API request', () => {
    const expiredAccess = createJwt(-60, 'access');
    const validRefresh = createJwt(86400, 'refresh');
    const freshAccess = createJwt(900, 'access');
    const freshRefresh = createJwt(86400, 'refresh');

    localStorage.setItem(AUTH_JWT_KEY, expiredAccess);
    localStorage.setItem(REFRESH_TOKEN_KEY, validRefresh);

    let responseBody: unknown;
    http.get('http://api.test/profile').subscribe(res => (responseBody = res));

    const refreshReq = httpMock.expectOne('http://auth.test/api/auth/refresh');
    expect(refreshReq.request.headers.has('Authorization')).toBe(false);
    refreshReq.flush({ username: 'user', accessToken: freshAccess, refreshToken: freshRefresh });

    const apiReq = httpMock.expectOne('http://api.test/profile');
    expect(apiReq.request.headers.get('Authorization')).toBe(`Bearer ${freshAccess}`);
    apiReq.flush({ ok: true });

    expect(responseBody).toEqual({ ok: true });
  });

  it('should reactively refresh and retry once when a request with an apparently valid token receives 401', () => {
    const staleAccess = createJwt(600, 'access');
    const validRefresh = createJwt(86400, 'refresh');
    const freshAccess = createJwt(900, 'access');
    const freshRefresh = createJwt(86400, 'refresh');

    localStorage.setItem(AUTH_JWT_KEY, staleAccess);
    localStorage.setItem(REFRESH_TOKEN_KEY, validRefresh);

    let responseBody: unknown;
    http.get('http://api.test/protected').subscribe(res => (responseBody = res));

    const initialReq = httpMock.expectOne('http://api.test/protected');
    expect(initialReq.request.headers.get('Authorization')).toBe(`Bearer ${staleAccess}`);
    initialReq.flush(null, { status: 401, statusText: 'Unauthorized' });

    const refreshReq = httpMock.expectOne('http://auth.test/api/auth/refresh');
    refreshReq.flush({ username: 'user', accessToken: freshAccess, refreshToken: freshRefresh });

    const retriedReq = httpMock.expectOne('http://api.test/protected');
    expect(retriedReq.request.headers.get('Authorization')).toBe(`Bearer ${freshAccess}`);
    retriedReq.flush({ retried: true });

    expect(responseBody).toEqual({ retried: true });
  });

  it('should fall back to an unauthenticated request when pre-flight refresh fails on a public endpoint', () => {
    localStorage.setItem(AUTH_JWT_KEY, createJwt(-60, 'access'));
    localStorage.setItem(REFRESH_TOKEN_KEY, createJwt(86400, 'refresh'));

    let responseBody: unknown;
    http.get('http://api.test/events/recent-upcoming').subscribe(res => (responseBody = res));

    const refreshReq = httpMock.expectOne('http://auth.test/api/auth/refresh');
    refreshReq.flush(null, { status: 401, statusText: 'Unauthorized' });

    const publicReq = httpMock.expectOne('http://api.test/events/recent-upcoming');
    expect(publicReq.request.headers.has('Authorization')).toBe(false);
    publicReq.flush([{ id: 1 }]);

    expect(responseBody).toEqual([{ id: 1 }]);
  });

  it('should bypass Authorization and refresh logic for static asset requests', () => {
    localStorage.setItem(AUTH_JWT_KEY, createJwt(-60, 'access'));
    localStorage.setItem(REFRESH_TOKEN_KEY, createJwt(86400, 'refresh'));

    http.get('./assets/i18n/en.json').subscribe();

    const assetReq = httpMock.expectOne('./assets/i18n/en.json');
    expect(assetReq.request.headers.has('Authorization')).toBe(false);
    assetReq.flush({});
  });

  it('should propagate 503 Service Unavailable from pre-flight refresh instead of masking it with an unauthenticated request', () => {
    localStorage.setItem(AUTH_JWT_KEY, createJwt(-60, 'access'));
    localStorage.setItem(REFRESH_TOKEN_KEY, createJwt(86400, 'refresh'));

    let status: number | undefined;
    http.get('http://api.test/protected-resource').subscribe({
      error: err => (status = err.status)
    });

    const refreshReq = httpMock.expectOne('http://auth.test/api/auth/refresh');
    refreshReq.flush(null, { status: 503, statusText: 'Service Unavailable' });

    httpMock.expectNone('http://api.test/protected-resource');
    expect(status).toBe(503);
  });

  it('should bypass refresh and Authorization logic for auth endpoints even when query parameters are present', () => {
    localStorage.setItem(AUTH_JWT_KEY, createJwt(900, 'access'));

    http.post('http://auth.test/api/auth/logout?source=manual', { refreshToken: 'rt' }).subscribe();

    const logoutReq = httpMock.expectOne('http://auth.test/api/auth/logout?source=manual');
    expect(logoutReq.request.headers.has('Authorization')).toBe(false);
    logoutReq.flush(null, { status: 204, statusText: 'No Content' });
  });
});
