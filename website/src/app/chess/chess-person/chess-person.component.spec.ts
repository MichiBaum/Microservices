import { describe, it, expect, beforeEach, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { BehaviorSubject, of } from 'rxjs';
import { ChessPersonComponent } from './chess-person.component';
import { ChessService } from '../../core/api-services/chess.service';
import { ChessEvent, ChessPlatform, Gender, Person } from '../../core/models/chess/chess.models';
import { RouterNavigationService } from '../../core/services/router-navigation.service';

describe('ChessPersonComponent', () => {
  let component: ChessPersonComponent;
  let fixture: ComponentFixture<ChessPersonComponent>;
  let routeData$: BehaviorSubject<{ person?: Person }>;
  let chessServiceMock: {
    personEvents: ReturnType<typeof vi.fn>;
    sortEvents: (events: ChessEvent[]) => ChessEvent[];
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

  const events: ChessEvent[] = [
    {
      id: 'event-old',
      title: 'Tata Steel 2023',
      location: 'Wijk aan Zee',
      url: undefined,
      embedUrl: undefined,
      dateFrom: '2023-01-14',
      dateTo: '2023-01-29',
      internalComment: '',
      platform: ChessPlatform.FIDE,
      categories: [{ id: 'cat-1', title: 'Classical', description: '' }]
    },
    {
      id: 'event-new',
      title: 'World Rapid 2024',
      location: 'New York',
      url: undefined,
      embedUrl: undefined,
      dateFrom: '2024-12-26',
      dateTo: '2024-12-28',
      internalComment: '',
      platform: ChessPlatform.FIDE,
      categories: [{ id: 'cat-2', title: 'Rapid', description: '' }]
    }
  ];

  beforeEach(async () => {
    routeData$ = new BehaviorSubject<{ person?: Person }>({ person: magnus });
    chessServiceMock = {
      personEvents: vi.fn().mockReturnValue(of(events)),
      sortEvents: (list: ChessEvent[]) =>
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
        event: {
          federation: 'Federation',
          birthday: 'Birthday',
          organizer: 'Organizer',
          location: 'Location'
        },
        platform: { FIDE: 'Fide' },
        person: {
          accounts: 'Accounts',
          'accounts-count': 'Linked Accounts',
          'events-count': 'Events Participated',
          'go-to-event': 'Go to Event',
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
