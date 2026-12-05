import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { PermissionService } from './permission.service';
import { AuthService } from '../api-services/auth.service';
import { Permissions } from '../config/permissions';

function encodeJwt(payload: object): string {
  const encode = (value: object) =>
    btoa(JSON.stringify(value)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  return `${encode({ alg: 'none', typ: 'JWT' })}.${encode(payload)}.signature`;
}

describe('PermissionService', () => {
  let service: PermissionService;
  let authServiceMock: {
    getJwtTokenFromLocalStorage: ReturnType<typeof vi.fn>;
    hasValidRefreshToken: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    authServiceMock = {
      getJwtTokenFromLocalStorage: vi.fn(),
      hasValidRefreshToken: vi.fn().mockReturnValue(false)
    };

    TestBed.configureTestingModule({
      providers: [
        PermissionService,
        { provide: AuthService, useValue: authServiceMock }
      ]
    });

    service = TestBed.inject(PermissionService);
  });

  it('should consider a token valid when exp is in the future and iat is in the past', () => {
    const now = Math.floor(Date.now() / 1000);
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue(
      encodeJwt({ sub: 'alice', iat: now - 10, exp: now + 900, permissions: ['CHESS_SERVICE', 'UNKNOWN_FUTURE_PERM'] })
    );

    expect(service.isAuthenticated()).toBe(true);
    expect(service.hasAnyOf([Permissions.CHESS_SERVICE])).toBe(true);
    expect(service.hasAnyOf([Permissions.ADMIN_SERVICE])).toBe(false);
  });

  it('should stay authenticated and preserve cached menu permissions when access token expired but refresh token is valid', () => {
    const now = Math.floor(Date.now() / 1000);
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue(
      encodeJwt({ sub: 'alice', iat: now - 1000, exp: now - 30, permissions: ['ADMIN_SERVICE'] })
    );
    authServiceMock.hasValidRefreshToken.mockReturnValue(true);

    expect(service.isAuthenticated()).toBe(true);
    expect(service.hasAnyOf([Permissions.ADMIN_SERVICE])).toBe(true);
  });

  it('should reject a token whose iat is far in the future beyond clock-skew leeway', () => {
    const now = Math.floor(Date.now() / 1000);
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue(
      encodeJwt({ sub: 'alice', iat: now + 600, exp: now + 1500, permissions: ['CHESS_SERVICE'] })
    );

    expect(service.isAuthenticated()).toBe(false);
    expect(service.hasAnyOf([Permissions.CHESS_SERVICE])).toBe(false);
  });

  it('should safely return false for malformed JWT strings without throwing', () => {
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue('not-a-valid-jwt');

    expect(service.getJwt()).toBeUndefined();
    expect(service.isAuthenticated()).toBe(false);
  });
});
