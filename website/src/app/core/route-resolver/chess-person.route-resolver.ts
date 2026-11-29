import {
  ActivatedRouteSnapshot,
  ResolveFn,
  Router,
  RouterStateSnapshot
} from "@angular/router";
import { ChessService } from "../api-services/chess.service";
import { catchError, EMPTY } from "rxjs";
import { inject } from "@angular/core";
import { Person } from "../models/chess/chess.models";

export const chessPersonRouteResolver: ResolveFn<Person | boolean> = (
  route: ActivatedRouteSnapshot,
  state: RouterStateSnapshot,
) => {
  const chessService = inject(ChessService);
  const router = inject(Router);

  const id = route.paramMap.get('id');
  if (id == undefined) {
    return EMPTY;
  }
  return chessService.person(id)
    .pipe(catchError(() => router.navigate(['/chess/persons/search'])));
};
