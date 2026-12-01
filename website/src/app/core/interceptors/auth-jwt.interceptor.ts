import {HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpRequest} from "@angular/common/http";
import {inject} from "@angular/core";
import {catchError, Observable, switchMap, throwError} from "rxjs";
import {AuthService} from "../api-services/auth.service";

const BYPASSED_AUTH_PATHS = [
    '/basic-authentication/authenticate',
    '/register',
    '/auth/refresh',
    '/auth/logout',
];

function isBypassedRequest(url: string): boolean {
    if (url.startsWith('./assets/') || url.startsWith('/assets/') || url.startsWith('assets/')) {
        return true;
    }
    return BYPASSED_AUTH_PATHS.some(path => url.endsWith(path));
}

function withBearerToken(req: HttpRequest<unknown>, token: string | null): HttpRequest<unknown> {
    if (!token) {
        return req;
    }
    return req.clone({
        headers: req.headers.set('Authorization', `Bearer ${token}`)
    });
}

export function authJwtInterceptor(req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<unknown>> {
    if (isBypassedRequest(req.url)) {
        return next(req);
    }

    const authService = inject(AuthService);
    let attemptedRefresh = false;

    const accessToken = authService.getJwtTokenFromLocalStorage();
    const accessTokenUsable = !!accessToken && !authService.isTokenExpired(accessToken, 10);

    const requestStream$: Observable<HttpEvent<unknown>> = !accessTokenUsable && authService.hasValidRefreshToken()
        ? (() => {
            attemptedRefresh = true;
            return authService.refreshTokens().pipe(
                switchMap(res => next(withBearerToken(req, res.accessToken))),
                catchError(() => next(req))
            );
        })()
        : next(withBearerToken(req, accessToken && !authService.isTokenExpired(accessToken) ? accessToken : null));

    return requestStream$.pipe(
        catchError((error: unknown) => {
            if (
                error instanceof HttpErrorResponse &&
                error.status === 401 &&
                !attemptedRefresh &&
                authService.hasValidRefreshToken()
            ) {
                attemptedRefresh = true;
                return authService.refreshTokens().pipe(
                    switchMap(res => next(withBearerToken(req, res.accessToken)))
                );
            }
            return throwError(() => error);
        })
    );
}
