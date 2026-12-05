import { describe, it, expect, beforeEach, vi } from 'vitest';
import { Component, computed, signal, WritableSignal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { PermissionService } from './permission.service';
import { AuthService } from '../api-services/auth.service';
import { Permissions } from '../config/permissions';
import { HasPermissionsDirective } from '../directives/has-permissions.directive';

function encodeJwt(payload: object): string {
  const encode = (value: object) =>
    btoa(JSON.stringify(value)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_');
  return `${encode({ alg: 'none', typ: 'JWT' })}.${encode(payload)}.signature`;
}

@Component({
  standalone: true,
  imports: [HasPermissionsDirective],
  template: `<span *hasPermissions="[chessPermission]" class="chess-secret">Allowed</span>`
})
class TestHostComponent {
  readonly chessPermission = Permissions.CHESS_SERVICE;
}

describe('PermissionService', () => {
  let service: PermissionService;
  let revisionSignal: WritableSignal<number>;
  let authServiceMock: {
    getJwtTokenFromLocalStorage: ReturnType<typeof vi.fn>;
    hasValidRefreshToken: ReturnType<typeof vi.fn>;
    authStateRevision: WritableSignal<number>['asReadonly'] extends () => infer R ? R : never;
  };

  beforeEach(() => {
    revisionSignal = signal(0);
    authServiceMock = {
      getJwtTokenFromLocalStorage: vi.fn(),
      hasValidRefreshToken: vi.fn().mockReturnValue(false),
      authStateRevision: revisionSignal.asReadonly()
    };

    TestBed.configureTestingModule({
      imports: [TestHostComponent],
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

  it('should reactively recompute computed() signals and *hasPermissions views when authStateRevision updates', () => {
    const now = Math.floor(Date.now() / 1000);
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue(null);

    const hasChessComputed = computed(() => service.hasAnyOf([Permissions.CHESS_SERVICE]));
    const fixture = TestBed.createComponent(TestHostComponent);
    fixture.detectChanges();

    expect(hasChessComputed()).toBe(false);
    expect(fixture.nativeElement.querySelector('.chess-secret')).toBeNull();

    // Simulate silent refresh populating a fresh JWT and bumping authStateRevision
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue(
      encodeJwt({ sub: 'alice', iat: now - 5, exp: now + 900, permissions: ['CHESS_SERVICE'] })
    );
    revisionSignal.update(v => v + 1);
    fixture.detectChanges();

    expect(hasChessComputed()).toBe(true);
    expect(fixture.nativeElement.querySelectorAll('.chess-secret').length).toBe(1);

    // Simulate another refresh rotation: view must remain rendered exactly once (no duplicate views)
    revisionSignal.update(v => v + 1);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.chess-secret').length).toBe(1);

    // Simulate logout clearing token and bumping authStateRevision
    authServiceMock.getJwtTokenFromLocalStorage.mockReturnValue(null);
    revisionSignal.update(v => v + 1);
    fixture.detectChanges();

    expect(hasChessComputed()).toBe(false);
    expect(fixture.nativeElement.querySelector('.chess-secret')).toBeNull();
  });
});
