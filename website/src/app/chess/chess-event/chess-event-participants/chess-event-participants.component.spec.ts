import { describe, it, expect, beforeEach, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { ChessEventParticipantsComponent } from './chess-event-participants.component';
import { ChessPlayerCardComponent } from '../chess-player-card/chess-player-card.component';
import { ChessService } from '../../../core/api-services/chess.service';
import { RouterNavigationService } from '../../../core/services/router-navigation.service';
import {
  ChessEvent,
  ChessPlatform,
  EventMode,
  GameVariant,
  Gender,
  Person
} from '../../../core/models/chess/chess.models';

describe('ChessEventParticipantsComponent', () => {
  let component: ChessEventParticipantsComponent;
  let fixture: ComponentFixture<ChessEventParticipantsComponent>;
  let chessServiceMock: { eventParticipants: ReturnType<typeof vi.fn> };

  const hikaru: Person = {
    id: 'person-hikaru',
    firstname: 'Hikaru',
    lastname: 'Nakamura',
    federation: 'USA',
    birthday: '1987-12-09',
    gender: Gender.MALE,
    accounts: [
      {
        id: 'acc-lichess',
        platformId: 'TSMFTXH',
        name: 'Hikaru',
        username: 'TSMFTXH',
        platform: ChessPlatform.LICHESS,
        url: 'https://lichess.org/@/TSMFTXH'
      },
      {
        id: 'acc-fide',
        platformId: '2016192',
        name: 'Nakamura, Hikaru',
        username: '2016192',
        platform: ChessPlatform.FIDE,
        url: 'https://ratings.fide.com/profile/2016192'
      },
      {
        id: 'acc-chesscom',
        platformId: 'Hikaru',
        name: 'Hikaru Nakamura',
        username: 'Hikaru',
        platform: ChessPlatform.CHESSCOM,
        url: 'https://www.chess.com/member/Hikaru'
      }
    ]
  };

  const magnus: Person = {
    id: 'person-magnus',
    firstname: 'Magnus',
    lastname: 'Carlsen',
    federation: 'NOR',
    birthday: '1990-11-30',
    gender: Gender.MALE,
    accounts: [
      {
        id: 'acc-magnus-fide',
        platformId: '1503014',
        name: 'Carlsen, Magnus',
        username: '1503014',
        platform: ChessPlatform.FIDE,
        url: 'https://ratings.fide.com/profile/1503014'
      }
    ]
  };

  const otbEventWithoutPlatform: ChessEvent = {
    id: 'event-otb-1',
    title: 'Local Club Open 2025',
    location: 'Bern',
    dateFrom: '2025-06-01',
    dateTo: '2025-06-02',
    eventMode: EventMode.OTB,
    organizer: null,
    platforms: [],
    timeControlCategories: [],
    variants: [GameVariant.STANDARD],
    categories: [],
    internalComment: ''
  };

  beforeEach(async () => {
    chessServiceMock = {
      eventParticipants: vi.fn().mockReturnValue(of([hikaru, magnus]))
    };

    await TestBed.configureTestingModule({
      imports: [ChessEventParticipantsComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ fallbackLang: 'en', lang: 'en' }),
        { provide: ChessService, useValue: chessServiceMock },
        { provide: RouterNavigationService, useValue: { open: vi.fn() } }
      ]
    }).compileComponents();

    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      general: { sort: 'Sort' },
      chess: {
        gender: { MALE: 'Male', FEMALE: 'Female', UNKNOWN: 'Unknown' },
        platform: {
          FIDE: 'Fide',
          CHESSCOM: 'Chess.com',
          LICHESS: 'Lichess',
          FREESTYLE: 'Freestyle'
        },
        person: { 'view-person': 'View Person' },
        event: {
          participants: 'Participants',
          federation: 'Federation',
          birthday: 'Birthday',
          'loading-participants': 'Loading participants...',
          'no-participants': 'No participants recorded yet.',
          sort: {
            firstname: 'Firstname',
            lastname: 'Lastname',
            federation: 'Federation',
            birthday: 'Birthday'
          }
        }
      }
    });
    translate.use('en');

    fixture = TestBed.createComponent(ChessEventParticipantsComponent);
    component = fixture.componentInstance;
  });

  it('should always pass all linked accounts ordered deterministically even when event has no platforms', async () => {
    fixture.componentRef.setInput('event', otbEventWithoutPlatform);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(chessServiceMock.eventParticipants).toHaveBeenCalledWith('event-otb-1');

    const cards = fixture.debugElement.queryAll(By.directive(ChessPlayerCardComponent));
    expect(cards).toHaveLength(2);

    // Sorted by lastname by default: Carlsen first, Nakamura second
    expect(cards[0].componentInstance.player()?.lastname).toBe('Carlsen');
    expect(cards[1].componentInstance.player()?.lastname).toBe('Nakamura');

    const hikaruAccounts = cards[1].componentInstance.accounts();
    expect(hikaruAccounts?.map((a: { platform: ChessPlatform }) => a.platform)).toEqual([
      ChessPlatform.FIDE,
      ChessPlatform.CHESSCOM,
      ChessPlatform.LICHESS
    ]);
  });

  it('should sort participants without mutating the source array', () => {
    const original = [hikaru, magnus];
    const sorted = component.sortParticipants(original, component.selectedSort());

    expect(sorted.map(p => p.lastname)).toEqual(['Carlsen', 'Nakamura']);
    expect(original.map(p => p.lastname)).toEqual(['Nakamura', 'Carlsen']);
  });

  it('should render empty state message when an event has zero participants', async () => {
    chessServiceMock.eventParticipants.mockReturnValue(of([]));
    fixture.componentRef.setInput('event', { ...otbEventWithoutPlatform, id: 'event-empty' });
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('No participants recorded yet.');
  });
});
