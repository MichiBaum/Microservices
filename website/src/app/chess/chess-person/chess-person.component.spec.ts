import { describe, it, expect, beforeEach, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { BehaviorSubject, of, Subject, throwError } from 'rxjs';
import { ChessPersonComponent } from './chess-person.component';
import { ChessService } from '../../core/api-services/chess.service';
import {
  ChessEventSummary,
  ChessPlatform,
  EventMode,
  GameVariant,
  Gender,
  Person,
  TimeControlCategory
} from '../../core/models/chess/chess.models';
import { RouterNavigationService } from '../../core/services/router-navigation.service';

describe('ChessPersonComponent', () => {
  let component: ChessPersonComponent;
  let fixture: ComponentFixture<ChessPersonComponent>;
  let routeData$: BehaviorSubject<{ person?: Person }>;
  let chessServiceMock: {
    personEvents: ReturnType<typeof vi.fn>;
    sortEvents: <T extends ChessEventSummary>(events: T[]) => T[];
  };
  let navigationServiceMock: { open: ReturnType<typeof vi.fn> };

  const magnus: Person = {
    id: 'person-1',
    firstname: 'Magnus',
    lastname: 'Carlsen',
    federation: 'NOR',
    birthday: '1990-11-30',
    gender: Gender.MALE,
    accounts: [
      {
        id: 'acc-1',
        platformId: '1503014',
        name: 'Magnus Carlsen',
        username: 'MagnusCarlsen',
        platform: ChessPlatform.FIDE,
        url: 'https://ratings.fide.com/profile/1503014'
      }
    ]
  };

  const events: ChessEventSummary[] = [
    {
      id: 'event-old',
      title: 'Tata Steel 2023',
      location: 'Wijk aan Zee',
      dateFrom: '2023-01-14',
      dateTo: '2023-01-29',
      eventMode: EventMode.OTB,
      organizer: null,
      platforms: [],
      timeControlCategories: [TimeControlCategory.CLASSICAL],
      variants: [GameVariant.STANDARD],
      categories: [{ id: 'cat-1', title: 'Classical', description: '' }]
    },
    {
      id: 'event-new',
      title: 'World Rapid 2024',
      location: 'New York',
      dateFrom: '2024-12-26',
      dateTo: '2024-12-28',
      eventMode: EventMode.OTB,
      organizer: { id: 'org-1', name: 'FIDE' },
      platforms: [ChessPlatform.FIDE],
      timeControlCategories: [TimeControlCategory.RAPID],
      variants: [GameVariant.STANDARD],
      categories: [{ id: 'cat-2', title: 'Rapid', description: '' }]
    }
  ];

  beforeEach(async () => {
    routeData$ = new BehaviorSubject<{ person?: Person }>({ person: magnus });
    chessServiceMock = {
      personEvents: vi.fn().mockReturnValue(of(events)),
      sortEvents: <T extends ChessEventSummary>(list: T[]) =>
        [...list].sort((a, b) => {
          if (a.dateFrom == undefined && b.dateFrom == undefined) return 0;
          if (a.dateFrom == undefined) return 1;
          if (b.dateFrom == undefined) return -1;
          return new Date(b.dateFrom).getTime() - new Date(a.dateFrom).getTime();
        })
    };
    navigationServiceMock = { open: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [ChessPersonComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ fallbackLang: 'en', lang: 'en' }),
        { provide: ActivatedRoute, useValue: { data: routeData$.asObservable() } },
        { provide: ChessService, useValue: chessServiceMock },
        { provide: RouterNavigationService, useValue: navigationServiceMock }
      ]
    }).compileComponents();

    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      chess: {
        gender: { MALE: 'Male', FEMALE: 'Female', UNKNOWN: 'Unknown' },
        event: {
          federation: 'Federation',
          birthday: 'Birthday',
          organizer: 'Organizer',
          location: 'Location',
          mode: { OTB: 'Over the Board', ONLINE: 'Online', HYBRID: 'Hybrid' }
        },
        platform: { FIDE: 'Fide' },
        timeControlCategory: { CLASSICAL: 'Classical', RAPID: 'Rapid' },
        person: {
          accounts: 'Accounts',
          'accounts-count': 'Linked Accounts',
          'error-participations': 'Could not load event participations.',
          'events-count': 'Events Participated',
          'go-to-event': 'Go to Event',
          'loading-participations': 'Loading event participations...',
          'no-participations': 'No event participations recorded yet.',
          participations: 'Event Participations'
        }
      }
    });
    translate.use('en');

    fixture = TestBed.createComponent(ChessPersonComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  });

  it('should render person metadata and linked accounts', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Magnus Carlsen');
    expect(text).toContain('NOR');
    expect(text).toContain('1990-11-30');
    expect(text).toContain('Fide (MagnusCarlsen)');

    component.openAccount(magnus.accounts[0]);
    expect(navigationServiceMock.open).toHaveBeenCalledWith('https://ratings.fide.com/profile/1503014');
  });

  it('should fetch and sort participated events newest-first', () => {
    expect(chessServiceMock.personEvents).toHaveBeenCalledWith('person-1');
    const sorted = component.sortedEvents();
    expect(sorted.map(e => e.id)).toEqual(['event-new', 'event-old']);

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('World Rapid 2024');
    expect(text).toContain('New York');
    expect(text).toContain('Tata Steel 2023');
  });

  it('should display loading state while participations are in flight without flashing empty message', () => {
    const pendingEvents$ = new Subject<ChessEventSummary[]>();
    chessServiceMock.personEvents.mockReturnValue(pendingEvents$.asObservable());

    routeData$.next({
      person: { ...magnus, id: 'person-loading' }
    });
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Loading event participations...');
    expect(text).not.toContain('No event participations recorded yet.');
  });

  it('should display error message when participations request fails', async () => {
    chessServiceMock.personEvents.mockReturnValue(throwError(() => new Error('Backend error')));

    routeData$.next({
      person: { ...magnus, id: 'person-error' }
    });
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Could not load event participations.');
    expect(text).not.toContain('No event participations recorded yet.');
  });

  it('should display empty state when person has no event participations', async () => {
    chessServiceMock.personEvents.mockReturnValue(of([]));
    routeData$.next({
      person: { ...magnus, id: 'person-2', accounts: [] }
    });
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('No event participations recorded yet.');
  });
});
