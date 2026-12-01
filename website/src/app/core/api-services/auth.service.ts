import {inject, Injectable} from "@angular/core";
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
import {catchError, EMPTY, finalize, Observable, shareReplay, Subject, tap, throwError} from "rxjs";
import {CustomErrorMatching, HttpErrorHandler} from "../config/http-error-handler.service";
import {UserInfoService} from "../services/user-info.service";
import {EnvironmentConfig} from "../config/environment.config";
import {JwtPayload} from "../models/jwtPayload.model";
import {jwtDecode} from "jwt-decode";

export const AUTH_JWT_KEY = 'Authentication';
export const REFRESH_TOKEN_KEY = 'RefreshToken';
export const ADMIN_COOKIE_ENABLED_KEY = 'AdminCookieEnabled';

@Injectable({providedIn: 'root'})
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly environment = inject(EnvironmentConfig);
  private readonly router = inject(RouterNavigationService);
  private readonly httpErrorConfig = inject(HttpErrorHandler);
  private readonly userInfoService = inject(UserInfoService);
  private readonly jwtName = AUTH_JWT_KEY;
  private readonly refreshTokenName = REFRESH_TOKEN_KEY;
  private readonly adminCookieEnabledKey = ADMIN_COOKIE_ENABLED_KEY;

  private refreshInProgress$: Observable<AuthenticationResponse> | null = null;

  successLoginEmitter = new Subject<void>();
  logoutEmitter = new Subject<void>();

  login(username: string, password: string, customErrorMatching: CustomErrorMatching) {
    const authentication: Authentication = {username, password};
    this.http.post<AuthenticationResponse>(this.environment.authenticationService() + '/basic-authentication/authenticate', authentication)
      .subscribe({
        next: (value) => {
          if (value.accessToken && value.refreshToken) {
            this.storeTokens(value.accessToken, value.refreshToken);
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

    const refreshToken = this.getRefreshTokenFromLocalStorage();
    if (!refreshToken || this.isTokenExpired(refreshToken)) {
      this.clearLocalSession();
      return throwError(() => new HttpErrorResponse({ status: 401, statusText: 'Refresh token missing or expired' }));
    }

    const body: RefreshTokenRequest = { refreshToken };
    this.refreshInProgress$ = this.http.post<AuthenticationResponse>(
      `${this.environment.authenticationService()}/auth/refresh`,
      body
    ).pipe(
      tap((response) => {
        if (response.accessToken && response.refreshToken) {
          this.storeTokens(response.accessToken, response.refreshToken);
          this.successLoginEmitter.next();
        }
      }),
      catchError((error: unknown) => {
        if (error instanceof HttpErrorResponse && (error.status === 401 || error.status === 403)) {
          this.clearLocalSession();
        }
        return throwError(() => error);
      }),
      finalize(() => {
        this.refreshInProgress$ = null;
      }),
      shareReplay({ bufferSize: 1, refCount: true })
    );

    return this.refreshInProgress$;
  }

  isTokenExpired(jwtString: string, skewSeconds = 0): boolean {
    try {
      const jwt = jwtDecode<JwtPayload>(jwtString);
      if (typeof jwt.exp !== 'number') {
        return true;
      }
      return (jwt.exp - skewSeconds) * 1000 <= Date.now();
    } catch {
      return true;
    }
  }

  logoutIfTokenExpired() {
    if (this.hasValidAccessToken()) {
      if (this.isAdminCookieEnabled() && !this.isAuthCookiePresent()) {
        this.setJwtAsCookie();
      }
      return;
    }

    if (this.hasValidRefreshToken()) {
      this.refreshTokens().subscribe({ error: () => {} });
      return;
    }

    if (this.jwtIsPresent() || this.refreshTokenIsPresent()) {
      this.logout(false);
    }
  }

  logout(navigate: boolean = true) {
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

  setJwtAsCookie() {
    const jwt = this.getJwtTokenFromLocalStorage();
    if (!jwt || this.isTokenExpired(jwt)) {
      return;
    }

    const decodedJwt = jwtDecode<JwtPayload>(jwt);
    const jwtExpirationDate = new Date(decodedJwt.exp * 1000);
    const maxCookieExpiration = new Date(Date.now() + (2 * 60 * 60 * 1000)); // Current time + 2 hours

    // Ensure the cookie never exceeds the JWT's valid expiration
    const expires = jwtExpirationDate < maxCookieExpiration ? jwtExpirationDate : maxCookieExpiration;
    const domain = this.getCookieDomain();
    const secureFlag = window.location.protocol === 'https:' ? '; Secure' : '';
    localStorage.setItem(this.adminCookieEnabledKey, 'true');
    document.cookie = `${this.jwtName}=${jwt}; expires=${expires.toUTCString()}; domain=${domain}; path=/; SameSite=Lax${secureFlag}`;
  }

  removeAuthCookie() {
    localStorage.removeItem(this.adminCookieEnabledKey);
    const domain = this.getCookieDomain();
    document.cookie = `${this.jwtName}=; expires=Thu, 01 Jan 1970 00:00:01 GMT; domain=${domain}; path=/; SameSite=Lax`;
  }

  private storeTokens(accessToken: string, refreshToken: string) {
    const shouldSyncCookie = this.isAdminCookieEnabled();
    localStorage.setItem(this.jwtName, accessToken);
    localStorage.setItem(this.refreshTokenName, refreshToken);
    if (shouldSyncCookie) {
      this.setJwtAsCookie();
    }
  }

  private isAdminCookieEnabled(): boolean {
    return this.isAuthCookiePresent() || localStorage.getItem(this.adminCookieEnabledKey) === 'true';
  }

  private clearLocalSession() {
    localStorage.removeItem(this.jwtName);
    localStorage.removeItem(this.refreshTokenName);
    this.removeAuthCookie();
    this.logoutEmitter.next();
  }

  private getCookieDomain(): string {
    const hostname = window.location.hostname;
    return hostname.startsWith('.') ? hostname : '.' + hostname;
  }
}
