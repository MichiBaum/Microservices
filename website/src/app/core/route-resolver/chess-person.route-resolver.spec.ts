import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, convertToParamMap, provideRouter, RedirectCommand, RouterStateSnapshot } from '@angular/router';
import { firstValueFrom, Observable, of, throwError } from 'rxjs';
import { chessPersonRouteResolver } from './chess-person.route-resolver';
import { ChessService } from '../api-services/chess.service';
import { Gender, Person } from '../models/chess/chess.models';

describe('chessPersonRouteResolver', () => {
  let chessServiceMock: { person: ReturnType<typeof vi.fn> };

  const validUuid = '11111111-1111-1111-1111-111111111111';
  const magnus: Person = {
    id: validUuid,
    firstname: 'Magnus',
    lastname: 'Carlsen',
    federation: 'NOR',
    gender: Gender.MALE,
    accounts: []
  };

  beforeEach(() => {
    chessServiceMock = {
      person: vi.fn().mockReturnValue(of(magnus))
    };

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: ChessService, useValue: chessServiceMock }
      ]
    });
  });

  function runResolver(id?: string): Promise<Person | RedirectCommand> {
    const route = {
      paramMap: convertToParamMap(id !== undefined ? { id } : {})
    } as unknown as ActivatedRouteSnapshot;
    const state = {} as RouterStateSnapshot;

    const result$ = TestBed.runInInjectionContext(() =>
      chessPersonRouteResolver(route, state)
    ) as Observable<Person | RedirectCommand>;

    return firstValueFrom(result$);
  }

  it('should resolve person when id is a valid UUID', async () => {
    const result = await runResolver(validUuid);

    expect(chessServiceMock.person).toHaveBeenCalledWith(validUuid);
    expect(result).toEqual(magnus);
  });

  it('should redirect via RedirectCommand without calling API when id is malformed', async () => {
    const result = await runResolver('not-a-uuid');

    expect(chessServiceMock.person).not.toHaveBeenCalled();
    expect(result).toBeInstanceOf(RedirectCommand);
    expect((result as RedirectCommand).redirectTo.toString()).toBe('/chess/persons/search');
  });

  it('should redirect via RedirectCommand when backend returns error', async () => {
    chessServiceMock.person.mockReturnValue(throwError(() => new Error('404')));

    const result = await runResolver(validUuid);

    expect(chessServiceMock.person).toHaveBeenCalledWith(validUuid);
    expect(result).toBeInstanceOf(RedirectCommand);
    expect((result as RedirectCommand).redirectTo.toString()).toBe('/chess/persons/search');
  });
});
