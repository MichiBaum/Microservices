import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, convertToParamMap, provideRouter, RedirectCommand, RouterStateSnapshot } from '@angular/router';
import { firstValueFrom, Observable, of, throwError } from 'rxjs';
import { chessEventRouteResolver } from './chess-event.route-resolver';
import { ChessService } from '../api-services/chess.service';
import { ChessEvent, EventMode, GameVariant } from '../models/chess/chess.models';

describe('chessEventRouteResolver', () => {
  let chessServiceMock: { event: ReturnType<typeof vi.fn> };

  const validUuid = '22222222-2222-2222-2222-222222222222';
  const clubChampionship: ChessEvent = {
    id: validUuid,
    title: 'Zurich Club Championship 2025',
    location: 'Zurich',
    dateFrom: '2025-05-10',
    dateTo: '2025-05-11',
    eventMode: EventMode.OTB,
    organizer: null,
    platforms: [],
    timeControlCategories: [],
    variants: [GameVariant.STANDARD],
    categories: [],
    internalComment: ''
  };

  beforeEach(() => {
    chessServiceMock = {
      event: vi.fn().mockReturnValue(of(clubChampionship))
    };

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: ChessService, useValue: chessServiceMock }
      ]
    });
  });

  function runResolver(id?: string): Promise<ChessEvent | RedirectCommand> {
    const route = {
      paramMap: convertToParamMap(id !== undefined ? { id } : {})
    } as unknown as ActivatedRouteSnapshot;
    const state = {} as RouterStateSnapshot;

    const result$ = TestBed.runInInjectionContext(() =>
      chessEventRouteResolver(route, state)
    ) as Observable<ChessEvent | RedirectCommand>;

    return firstValueFrom(result$);
  }

  it('should resolve event when id is a valid UUID', async () => {
    const result = await runResolver(validUuid);

    expect(chessServiceMock.event).toHaveBeenCalledWith(validUuid);
    expect(result).toEqual(clubChampionship);
  });

  it('should redirect to /chess/events via RedirectCommand without calling API when id is malformed', async () => {
    const result = await runResolver('invalid-event-id');

    expect(chessServiceMock.event).not.toHaveBeenCalled();
    expect(result).toBeInstanceOf(RedirectCommand);
    expect((result as RedirectCommand).redirectTo.toString()).toBe('/chess/events');
  });

  it('should redirect to /chess/events via RedirectCommand when backend returns 404 or error', async () => {
    chessServiceMock.event.mockReturnValue(throwError(() => new Error('404 Not Found')));

    const result = await runResolver(validUuid);

    expect(chessServiceMock.event).toHaveBeenCalledWith(validUuid);
    expect(result).toBeInstanceOf(RedirectCommand);
    expect((result as RedirectCommand).redirectTo.toString()).toBe('/chess/events');
  });
});
