import {inject, Injectable} from "@angular/core";
import {HttpClient, HttpParams} from "@angular/common/http";
import {
  Account,
  ChessEngine,
  ChessEvent,
  ChessEventCategory,
  ChessEventCategoryWithEvents,
  ChessEventOrganizer,
  ChessEventSummary,
  ChessGame,
  ChessOpening,
  ChessOpeningMove,
  OpeningEvaluation,
  Person,
  PopularChessOpening,
  SearchAccount,
  SearchChessEvent,
  SearchPerson,
  WriteAccount,
  WriteChessEngine,
  WriteChessEvent,
  WriteChessEventCategory,
  WriteChessEventOrganizer,
  WriteChessGame,
  WriteOpeningEvaluation,
  WriteOpeningMove,
  WritePerson
} from "../models/chess/chess.models";
import {Observable, throwError} from "rxjs";
import {EnvironmentConfig} from "../config/environment.config";
import {parseLocalDate} from "../utils/chess-date.util";

@Injectable({providedIn: 'root'})
export class ChessService {
  private http = inject(HttpClient);
  private readonly environment = inject(EnvironmentConfig);

  searchPersons(searchPerson: SearchPerson): Observable<Person[]> {
    let params = new HttpParams();
    if (searchPerson.firstname?.trim()) {
      params = params.set('firstname', searchPerson.firstname.trim());
    }
    if (searchPerson.lastname?.trim()) {
      params = params.set('lastname', searchPerson.lastname.trim());
    }
    if (searchPerson.federation?.trim()) {
      params = params.set('federation', searchPerson.federation.trim());
    }
    if (searchPerson.pageNumber !== undefined) {
      params = params.set('pageNumber', searchPerson.pageNumber);
    }
    if (searchPerson.pageSize !== undefined) {
      params = params.set('pageSize', searchPerson.pageSize);
    }
    return this.http.get<Person[]>(this.environment.chessService() + '/persons/search', {params});
  }

  persons(): Observable<Person[]> {
    return this.http.get<Person[]>(this.environment.chessService() + '/persons')
  }

  person(id: string): Observable<Person> {
    return this.http.get<Person>(this.environment.chessService() + '/persons/' + id)
  }

  personEvents(id: string): Observable<ChessEventSummary[]> {
    return this.http.get<ChessEventSummary[]>(this.environment.chessService() + '/persons/' + id + '/events')
  }

  events(): Observable<ChessEvent[]> {
    return this.http.get<ChessEvent[]>(this.environment.chessService() + '/events')
  }

  searchEvents(search: SearchChessEvent): Observable<ChessEvent[]> {
    let params = new HttpParams();
    Object.entries(search).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    });
    return this.http.get<ChessEvent[]>(this.environment.chessService() + '/events/search', { params })
  }

  eventsRecentUpcoming(): Observable<ChessEvent[]> {
    return this.http.get<ChessEvent[]>(this.environment.chessService() + '/events/recent-upcoming')
  }

  event(id: string): Observable<ChessEvent> {
    return this.http.get<ChessEvent>(this.environment.chessService() + '/events/' + id)
  }

  eventParticipants(id: string): Observable<Person[]> {
    return this.http.get<Person[]>(this.environment.chessService() + '/events/' + id + "/participants")
  }

  eventCategories(): Observable<ChessEventCategory[]> {
    return this.http.get<ChessEventCategory[]>(this.environment.chessService() + '/event-categories')
  }

  eventCategoriesWithEvents(): Observable<ChessEventCategoryWithEvents[]> {
    return this.http.get<ChessEventCategoryWithEvents[]>(this.environment.chessService() + '/event-categories/with-events')
  }

  eventOrganizers(): Observable<ChessEventOrganizer[]> {
    return this.http.get<ChessEventOrganizer[]>(this.environment.chessService() + '/event-organizers')
  }

  saveOrganizer(id: string, organizer: WriteChessEventOrganizer): Observable<ChessEventOrganizer> {
    if (id !== undefined && id !== '') {
      return this.http.put<ChessEventOrganizer>(this.environment.chessService() + '/event-organizers/' + id, organizer);
    }
    return this.http.post<ChessEventOrganizer>(this.environment.chessService() + '/event-organizers', organizer);
  }

  deleteOrganizer(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + '/event-organizers/' + id);
  }

  eventGames(id: string): Observable<ChessGame[]> {
    return this.http.get<ChessGame[]>(this.environment.chessService() + '/events/' + id + "/games")
  }

  accountsSearch(search: SearchAccount): Observable<Account[]> {
    return this.http.get<Account[]>(this.environment.chessService() + '/accounts/search', { params: {...search} });
  }

  personsAccounts(id: string): Observable<Account[]> {
    return this.http.get<Account[]>(this.environment.chessService() + `/persons/${id}/accounts`)
  }

  accounts(): Observable<Account[]> {
    return this.http.get<Account[]>(this.environment.chessService() + '/accounts')
  }

  saveAccount(id: string, account: WriteAccount): Observable<Account> {
    if(id !== undefined && id !== ''){
      return this.http.put<Account>(this.environment.chessService() + "/accounts/" + id, account)
    } else {
      return this.http.post<Account>(this.environment.chessService() + "/accounts", account)
    }
  }

  deleteAccount(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + '/accounts/' + id)
  }

  importGames(id: string): Observable<void> {
    return this.http.get<void>(this.environment.chessService() + '/accounts/' + id + '/load-games')
  }

  /**
   * Saves a chess event by sending it to the chess service endpoint.
   * Uses POST when creating a new event and PUT when updating an existing event.
   */
  saveEvent(id: string, event: WriteChessEvent): Observable<ChessEvent> {
    if (id !== undefined && id !== '') {
      return this.http.put<ChessEvent>(this.environment.chessService() + '/events/' + id, event);
    }
    return this.http.post<ChessEvent>(this.environment.chessService() + '/events', event);
  }

  deleteEvent(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + '/events/' + id)
  }

  saveGame(id: string | undefined, game: WriteChessGame): Observable<ChessGame> {
    if(id !== undefined && id !== ''){
      return this.http.put<ChessGame>(this.environment.chessService() + "/games/" + id, game)
    } else {
      return this.http.post<ChessGame>(this.environment.chessService() + "/games", game)
    }
  }

  getGame(id: string): Observable<ChessGame> {
    return this.http.get<ChessGame>(this.environment.chessService() + '/games/' + id)
  }

  deleteGame(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + '/games/' + id)
  }

  getGamesBetweenAccounts(ids: string[]): Observable<ChessGame[]> {
    let params = new HttpParams();
    ids.forEach(id => {
      params = params.append('ids', id);
    });
    return this.http.get<ChessGame[]>(this.environment.chessService() + '/games/by-accounts', { params });
  }

  savePerson(id: string, person: WritePerson): Observable<Person>{
    let endPoint = "/persons"
    if(id !== undefined && id !== '')
      endPoint = endPoint + "/" + id
    return this.http.put<Person>(this.environment.chessService() + endPoint, person)
  }

  saveCategory(id: string, category: WriteChessEventCategory): Observable<ChessEventCategory> {
    if (id !== undefined && id !== '') {
      return this.http.put<ChessEventCategory>(this.environment.chessService() + '/event-categories/' + id, category);
    }
    return this.http.post<ChessEventCategory>(this.environment.chessService() + '/event-categories', category);
  }

  deleteCategory(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + '/event-categories/' + id);
  }

  sortEvents<T extends ChessEventSummary>(events: T[]): T[] {
    return [...events].sort((a, b) => {
      const dateA = parseLocalDate(a.dateFrom);
      const dateB = parseLocalDate(b.dateFrom);
      if (dateA == null && dateB == null) return 0;
      if (dateA == null) return 1;
      if (dateB == null) return -1;
      return dateB.getTime() - dateA.getTime();
    });
  }

  engines(): Observable<ChessEngine[]> {
    return this.http.get<ChessEngine[]>(this.environment.chessService() + '/engines')
  }

  createEngine(engine: WriteChessEngine): Observable<WriteChessEngine> {
    return this.http.put<WriteChessEngine>(this.environment.chessService() + '/engines', engine)
  }

  updateEngine(id: string, engine: WriteChessEngine): Observable<WriteChessEngine> {
    return this.http.post<WriteChessEngine>(this.environment.chessService() + `/engines/${id}`, engine)
  }

  openings(): Observable<ChessOpening[]> {
    return this.http.get<ChessOpening[]>(this.environment.chessService() + '/openings')
  }

  startingOpenings(): Observable<ChessOpening[]> {
    return this.http.get<ChessOpening[]>(this.environment.chessService() + '/openings/starting')
  }

  popularOpenings(): Observable<PopularChessOpening[]> {
    return this.http.get<PopularChessOpening[]>(this.environment.chessService() + '/openings/popular')
  }

  openingMoves(id: string): Observable<ChessOpeningMove> {
    return this.http.get<ChessOpeningMove>(this.environment.chessService() + `/openings/${id}/moves`)
  }

  openingChildrenMoves(id: string, maxDepth: number): Observable<ChessOpeningMove> {
    return this.http.get<ChessOpeningMove>(this.environment.chessService() + `/openings/${id}/children?maxDepth=${maxDepth}`)
  }

  openingMove(move: WriteOpeningMove): Observable<WriteOpeningMove> {
    let endPoint = "/openings/moves"
    if(move.id !== undefined && move.id !== '')
      endPoint = endPoint + "/" + move.id
    return this.http.post<WriteOpeningMove>(this.environment.chessService() + endPoint, move)
  }

  opening(opening: ChessOpening): Observable<ChessOpening> {
    return this.http.post<ChessOpening>(this.environment.chessService() + '/openings', opening)
  }

  deleteOpening(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + `/openings/${id}`)
  }

  deleteOpeningMove(id: string): Observable<void> {
    return this.http.delete<void>(this.environment.chessService() + `/openings/moves/${id}`)
  }

  openingEvaluations(moveId: string): Observable<OpeningEvaluation[]> {
    return this.http.get<OpeningEvaluation[]>(this.environment.chessService() + `/openings/moves/${moveId}/evaluations`);
  }

  deleteOpeningEvaluation(id: string): Observable<boolean> {
    return this.http.delete<boolean>(this.environment.chessService() + `/openings/evaluations/${id}`);
  }

  openingEvaluation(id: string, moveId: string, evaluation: WriteOpeningEvaluation): Observable<OpeningEvaluation> {
    if(moveId === undefined || moveId == '')
      return throwError(() => new Error('Move ID is required.'));
    if(id === undefined || id == '')
      return this.http.post<OpeningEvaluation>(this.environment.chessService() + `/openings/moves/${moveId}/evaluations`, evaluation)
    else
      return this.http.put<OpeningEvaluation>(this.environment.chessService() + `/openings/moves/${moveId}/evaluations/${id}`, evaluation)
  }
}
