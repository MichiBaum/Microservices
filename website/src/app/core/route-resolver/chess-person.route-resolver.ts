import {
  ActivatedRouteSnapshot,
  RedirectCommand,
  ResolveFn,
  Router,
} from "@angular/router";
import { ChessService } from "../api-services/chess.service";
import { catchError, of } from "rxjs";
import { inject } from "@angular/core";
import { Person } from "../models/chess/chess.models";

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export const chessPersonRouteResolver: ResolveFn<Person> = (
  route: ActivatedRouteSnapshot,
) => {
  const chessService = inject(ChessService);
  const router = inject(Router);
  const fallbackRedirect = () => new RedirectCommand(router.parseUrl('/chess/persons/search'));

  const id = route.paramMap.get('id');
  if (!id || !UUID_PATTERN.test(id)) {
    return of(fallbackRedirect());
  }
  return chessService.person(id)
    .pipe(catchError(() => of(fallbackRedirect())));
};
