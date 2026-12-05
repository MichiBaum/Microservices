import {inject, Injectable, OnDestroy, signal} from "@angular/core";
import {HttpClient, HttpErrorResponse} from "@angular/common/http";
import {
  Authentication,
  AuthenticationResponse,
  LogoutRequest,
  RefreshTokenRequest,
  Register,
  RegisterResponse
} from "../models/authentication.model";
import {RouterNavigationService} from "../services/router-navigation.service";
import {catchError, EMPTY, finalize, firstValueFrom, map, Observable, shareReplay, Subject, throwError} from "rxjs";
import {CustomErrorMatching, HttpErrorHandler} from "../config/http-error-handler.service";
import {UserInfoService} from "../services/user-info.service";
import {EnvironmentConfig} from "../config/environment.config";
import {JwtPayload} from "../models/jwtPayload.model";
import {jwtDecode} from "jwt-decode";

export const AUTH_JWT_KEY = 'Authentication';
export const REFRESH_TOKEN_KEY = 'RefreshToken';
export const ADMIN_COOKIE_ENABLED_KEY = 'AdminCookieEnabled';
export const AUTH_REFRESH_LOCK_NAME = 'michibaum-auth-refresh';

const PROACTIVE_REFRESH_LEAD_SECONDS = 60;
const MIN_PROACTIVE_REFRESH_DELAY_MS = 5_000;

@Injectable({providedIn: 'root'})
export class AuthService implements OnDestroy {
  private readonly http = inject(HttpClient);
  private readonly environment = inject(EnvironmentConfig);
  private readonly router = inject(RouterNavigationService);
  private readonly httpErrorConfig = inject(HttpErrorHandler);
  private readonly userInfoService = inject(UserInfoService);
  private readonly jwtName = AUTH_JWT_KEY;
  private readonly refreshTokenName = REFRESH_TOKEN_KEY;
  private readonly adminCookieEnabledKey = ADMIN_COOKIE_ENABLED_KEY;

  private refreshInProgress$: Observable<AuthenticationResponse> | null = null;
  private proactiveRefreshTimer: ReturnType<typeof setTimeout> | null = null;
  private readonly sessionRevision = signal(0);

  readonly authStateRevision = this.sessionRevision.asReadonly();

  successLoginEmitter = new Subject<void>();
  logoutEmitter = new Subject<void>();

  private readonly storageListener = (event: StorageEvent): void => {
    if (event.key !== null && event.key !== this.jwtName && event.key !== this.refreshTokenName) {
      return;
    }
    this.bumpSessionRevision();
    if (this.isAuthenticated()) {
      if (this.isAdminCookieEnabled() && this.hasValidAccessToken()) {
        this.setJwtAsCookie();
      }
      this.scheduleProactiveRefresh();
      this.successLoginEmitter.next();
    } else {
      this.clearProactiveRefreshTimer();
      this.removeAuthCookie();
      this.logoutEmitter.next();
    }
  };

  private readonly visibilityListener = (): void => {
    if (typeof document === 'undefined' || document.visibilityState !== 'visible') {
      return;
    }
    if (!this.hasValidAccessToken(PROACTIVE_REFRESH_LEAD_SECONDS) && this.hasValidRefreshToken()) {
      this.refreshTokens().pipe(catchError(() => EMPTY)).subscribe();
    } else if (this.hasValidAccessToken()) {
      this.scheduleProactiveRefresh();
    }
  };

  constructor() {
    if (typeof window !== 'undefined') {
      window.addEventListener('storage', this.storageListener);
    }
    if (typeof document !== 'undefined') {
      document.addEventListener('visibilitychange', this.visibilityListener);
    }
  }

  ngOnDestroy(): void {
    this.clearProactiveRefreshTimer();
    if (typeof window !== 'undefined') {
      window.removeEventListener('storage', this.storageListener);
    }
    if (typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', this.visibilityListener);
    }
  }

  login(username: string, password: string, customErrorMatching: CustomErrorMatching) {
    const authentication: Authentication = {username, password};
    this.http.post<AuthenticationResponse>(this.environment.authenticationService() + '/basic-authentication/authenticate', authentication)
      .subscribe({
        next: (value) => {
          if (value.accessToken && value.refreshToken) {
            this.storeTokens(value.accessToken, value.refreshToken, true);
            this.successLoginEmitter.next();
            this.router.home();
          }
        },
        error: (err) => {
          this.httpErrorConfig.handleError(err, this.userInfoService, customErrorMatching);
        }
      });
  }

  register(registerUser: Register, customErrorMatching: CustomErrorMatching): Observable<RegisterResponse> {
    return this.http.post<RegisterResponse>(this.environment.authenticationService() + '/register', registerUser)
      .pipe(catchError(err => this.httpErrorConfig.handleError(err, this.userInfoService, customErrorMatching)));
  }

  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return this.http.post<void>(
      `${this.environment.authenticationService()}/basic-authentication/change-password`,
      { currentPassword, newPassword }
    );
  }

  refreshTokens(): Observable<AuthenticationResponse> {
    if (this.refreshInProgress$) {
      return this.refreshInProgress$;
    }

    const snapshotRefreshToken = this.getRefreshTokenFromLocalStorage();
    if (!snapshotRefreshToken || this.isTokenExpired(snapshotRefreshToken)) {
      this.clearLocalSession();
      return throwError(() => new HttpErrorResponse({ status: 401, statusText: 'Refresh token missing or expired' }));
    }

    const locksApi = typeof navigator !== 'undefined' ? navigator.locks : undefined;
    const refreshSource$: Observable<AuthenticationResponse> = locksApi?.request
      ? this.executeWithCrossTabLock(locksApi, snapshotRefreshToken)
      : this.executeRefreshHttp(snapshotRefreshToken);

    this.refreshInProgress$ = refreshSource$.pipe(
      finalize(() => {
        this.refreshInProgress$ = null;
      }),
      shareReplay({ bufferSize: 1, refCount: true })
    );

    return this.refreshInProgress$;
  }

  isTokenExpired(jwtString: string, skewSeconds = 0): boolean {
    const jwt = this.decodeJwtSafe(jwtString);
    if (!jwt || typeof jwt.exp !== 'number') {
      return true;
    }
    return (jwt.exp - skewSeconds) * 1000 <= Date.now();
  }

  initializeSession() {
    if (this.hasValidAccessToken(PROACTIVE_REFRESH_LEAD_SECONDS)) {
      if (this.isAdminCookieEnabled() && !this.isAuthCookiePresent()) {
        this.setJwtAsCookie();
      }
      this.scheduleProactiveRefresh();
      return;
    }

    if (this.hasValidRefreshToken()) {
      this.refreshTokens().pipe(catchError(() => EMPTY)).subscribe();
      return;
    }

    if (this.jwtIsPresent() || this.refreshTokenIsPresent()) {
      this.logout(false);
    }
  }

  logout(navigate = true) {
    const refreshToken = this.getRefreshTokenFromLocalStorage();
    this.clearLocalSession();

    if (refreshToken) {
      const body: LogoutRequest = { refreshToken };
      this.http.post<void>(`${this.environment.authenticationService()}/auth/logout`, body)
        .pipe(catchError(() => EMPTY))
        .subscribe();
    }

    if (navigate) {
      this.router.home();
    }
  }

  getJwtTokenFromLocalStorage(): string | null {
    return localStorage.getItem(this.jwtName);
  }

  getRefreshTokenFromLocalStorage(): string | null {
    return localStorage.getItem(this.refreshTokenName);
  }

  jwtIsPresent(): boolean {
    const jwt = this.getJwtTokenFromLocalStorage();
    return !(jwt == null || jwt === "");
  }

  refreshTokenIsPresent(): boolean {
    const refreshToken = this.getRefreshTokenFromLocalStorage();
    return !(refreshToken == null || refreshToken === "");
  }

  hasValidAccessToken(skewSeconds = 0): boolean {
    const jwt = this.getJwtTokenFromLocalStorage();
    return !!jwt && !this.isTokenExpired(jwt, skewSeconds);
  }

  hasValidRefreshToken(skewSeconds = 0): boolean {
    const refreshToken = this.getRefreshTokenFromLocalStorage();
    return !!refreshToken && !this.isTokenExpired(refreshToken, skewSeconds);
  }

  isAuthenticated(): boolean {
    this.sessionRevision();
    return this.hasValidAccessToken() || this.hasValidRefreshToken();
  }

  navigate() {
    this.router.home();
  }

  isAuthCookiePresent(): boolean {
    return document.cookie
      .split(';')
      .some(cookie => {
        const trimmed = cookie.trim();
        return trimmed.startsWith(`${this.jwtName}=`) && trimmed.length > this.jwtName.length + 1;
      });
  }

  enableAdminCookie() {
    localStorage.setItem(this.adminCookieEnabledKey, 'true');
    if (this.hasValidAccessToken(10)) {
      this.setJwtAsCookie();
    }
  }

  openExternalWithAuthCookie(url: string) {
    this.enableAdminCookie();
    if (this.hasValidAccessToken(10)) {
      this.setJwtAsCookie();
      window.open(url, '_blank');
      return;
    }

    if (!this.hasValidRefreshToken()) {
      window.open(url, '_blank');
      return;
    }

    const popup = window.open('about:blank', '_blank');
    this.refreshTokens().subscribe({
      next: () => {
        this.setJwtAsCookie();
        if (popup) {
          popup.opener = null;
          popup.location.href = url;
        } else {
          window.open(url, '_blank');
        }
      },
      error: () => {
        popup?.close();
      }
    });
  }

  setJwtAsCookie() {
    const jwt = this.getJwtTokenFromLocalStorage();
    if (!jwt || this.isTokenExpired(jwt)) {
      return;
    }

    const decodedJwt = this.decodeJwtSafe(jwt);
    if (!decodedJwt) {
      return;
    }
    const jwtExpirationDate = new Date(decodedJwt.exp * 1000);
    const maxCookieExpiration = new Date(Date.now() + (2 * 60 * 60 * 1000)); // Current time + 2 hours

    // Ensure the cookie never exceeds the JWT's valid expiration
    const expires = jwtExpirationDate < maxCookieExpiration ? jwtExpirationDate : maxCookieExpiration;
    const domainAttribute = this.getCookieDomainAttribute();
    const secureFlag = window.location.protocol === 'https:' ? '; Secure' : '';
    localStorage.setItem(this.adminCookieEnabledKey, 'true');
    document.cookie = `${this.jwtName}=${jwt}; expires=${expires.toUTCString()}${domainAttribute}; path=/; SameSite=Lax${secureFlag}`;
  }

  removeAuthCookie() {
    localStorage.removeItem(this.adminCookieEnabledKey);
    const domainAttribute = this.getCookieDomainAttribute();
    document.cookie = `${this.jwtName}=; expires=Thu, 01 Jan 1970 00:00:01 GMT${domainAttribute}; path=/; SameSite=Lax`;
  }

  private executeWithCrossTabLock(
    locksApi: LockManager,
    snapshotRefreshToken: string
  ): Observable<AuthenticationResponse> {
    return new Observable<AuthenticationResponse>(subscriber => {
      locksApi.request(AUTH_REFRESH_LOCK_NAME, () => {
        const latestRefresh = this.getRefreshTokenFromLocalStorage();
        const latestAccess = this.getJwtTokenFromLocalStorage();
        if (
          latestRefresh &&
          latestRefresh !== snapshotRefreshToken &&
          latestAccess &&
          !this.isTokenExpired(latestAccess, 10)
        ) {
          if (this.isAdminCookieEnabled()) {
            this.setJwtAsCookie();
          }
          this.scheduleProactiveRefresh();
          this.bumpSessionRevision();
          this.successLoginEmitter.next();
          const decoded = this.decodeJwtSafe(latestAccess);
          subscriber.next({
            username: decoded?.sub ?? '',
            accessToken: latestAccess,
            refreshToken: latestRefresh
          });
          subscriber.complete();
          return Promise.resolve();
        }

        const effectiveRefresh = latestRefresh ?? snapshotRefreshToken;
        if (!effectiveRefresh || this.isTokenExpired(effectiveRefresh)) {
          this.clearLocalSession();
          subscriber.error(new HttpErrorResponse({ status: 401, statusText: 'Refresh token missing or expired' }));
          return Promise.resolve();
        }

        return firstValueFrom(this.executeRefreshHttp(effectiveRefresh)).then(
          res => {
            subscriber.next(res);
            subscriber.complete();
          },
          err => {
            subscriber.error(err);
          }
        );
      }).catch(err => subscriber.error(err));
    });
  }

  private executeRefreshHttp(refreshToken: string): Observable<AuthenticationResponse> {
    const body: RefreshTokenRequest = { refreshToken };
    return this.http.post<AuthenticationResponse>(
      `${this.environment.authenticationService()}/auth/refresh`,
      body
    ).pipe(
      map((response) => {
        if (response.accessToken && response.refreshToken) {
          this.storeTokens(response.accessToken, response.refreshToken, false);
          this.successLoginEmitter.next();
          return {
            username: response.username,
            accessToken: this.getJwtTokenFromLocalStorage() ?? response.accessToken,
            refreshToken: this.getRefreshTokenFromLocalStorage() ?? response.refreshToken
          };
        }
        return response;
      }),
      catchError((error: unknown) => {
        if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) {
          const currentStoredRefresh = this.getRefreshTokenFromLocalStorage();
          if (!currentStoredRefresh || currentStoredRefresh === refreshToken || !this.hasValidRefreshToken()) {
            this.clearLocalSession();
          }
        }
        return throwError(() => error);
      })
    );
  }

  private storeTokens(accessToken: string, refreshToken: string, forceOverwrite: boolean) {
    if (!forceOverwrite) {
      const existingRefresh = this.getRefreshTokenFromLocalStorage();
      if (existingRefresh) {
        const existingIssuedAtMs = this.getTokenIssuedAtMillis(existingRefresh);
        const incomingIssuedAtMs = this.getTokenIssuedAtMillis(refreshToken);
        if (
          existingIssuedAtMs !== null &&
          incomingIssuedAtMs !== null &&
          incomingIssuedAtMs < existingIssuedAtMs
        ) {
          this.scheduleProactiveRefresh();
          this.bumpSessionRevision();
          return;
        }
      }
    }

    const shouldSyncCookie = this.isAdminCookieEnabled();
    localStorage.setItem(this.jwtName, accessToken);
    localStorage.setItem(this.refreshTokenName, refreshToken);
    if (shouldSyncCookie) {
      this.setJwtAsCookie();
    }
    this.scheduleProactiveRefresh();
    this.bumpSessionRevision();
  }

  private scheduleProactiveRefresh() {
    this.clearProactiveRefreshTimer();
    if (typeof document !== 'undefined' && document.visibilityState === 'hidden') {
      return;
    }
    const accessToken = this.getJwtTokenFromLocalStorage();
    if (!accessToken || this.isTokenExpired(accessToken) || !this.hasValidRefreshToken()) {
      return;
    }
    const decoded = this.decodeJwtSafe(accessToken);
    if (!decoded || typeof decoded.exp !== 'number') {
      return;
    }

    const targetRefreshTimeMs = (decoded.exp - PROACTIVE_REFRESH_LEAD_SECONDS) * 1000;
    const delayMs = Math.max(targetRefreshTimeMs - Date.now(), MIN_PROACTIVE_REFRESH_DELAY_MS);
    this.proactiveRefreshTimer = setTimeout(() => {
      this.proactiveRefreshTimer = null;
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') {
        return;
      }
      if (this.hasValidRefreshToken() && !this.hasValidAccessToken(PROACTIVE_REFRESH_LEAD_SECONDS)) {
        this.refreshTokens().pipe(catchError(() => EMPTY)).subscribe();
      }
    }, delayMs);
  }

  private clearProactiveRefreshTimer() {
    if (this.proactiveRefreshTimer !== null) {
      clearTimeout(this.proactiveRefreshTimer);
      this.proactiveRefreshTimer = null;
    }
  }

  private decodeJwtSafe(jwtString: string): JwtPayload | null {
    try {
      return jwtDecode<JwtPayload>(jwtString);
    } catch {
      return null;
    }
  }

  private getTokenIssuedAtMillis(jwtString: string): number | null {
    const decoded = this.decodeJwtSafe(jwtString);
    if (!decoded) {
      return null;
    }
    if (typeof decoded.iat_ms === 'number') {
      return decoded.iat_ms;
    }
    if (typeof decoded.iat === 'number') {
      return decoded.iat * 1000;
    }
    return null;
  }

  private isAdminCookieEnabled(): boolean {
    return this.isAuthCookiePresent() || localStorage.getItem(this.adminCookieEnabledKey) === 'true';
  }

  private clearLocalSession() {
    this.clearProactiveRefreshTimer();
    localStorage.removeItem(this.jwtName);
    localStorage.removeItem(this.refreshTokenName);
    this.removeAuthCookie();
    this.bumpSessionRevision();
    this.logoutEmitter.next();
  }

  private bumpSessionRevision() {
    this.sessionRevision.update(version => version + 1);
  }

  private getCookieDomainAttribute(): string {
    const hostname = window.location.hostname;
    if (
      !hostname ||
      hostname === 'localhost' ||
      /^\d{1,3}(\.\d{1,3}){3}$/.test(hostname) ||
      hostname.includes(':')
    ) {
      return '';
    }
    const domain = hostname.startsWith('.') ? hostname : `.${hostname}`;
    return `; domain=${domain}`;
  }
}
