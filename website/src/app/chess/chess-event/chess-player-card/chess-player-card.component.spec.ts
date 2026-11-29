import { describe, it, expect, beforeEach } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter, RouterLink } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { ChessPlayerCardComponent } from './chess-player-card.component';
import { ChessPlatform, Gender, Person } from '../../../core/models/chess/chess.models';

describe('ChessPlayerCardComponent', () => {
  let fixture: ComponentFixture<ChessPlayerCardComponent>;

  const magnus: Person = {
    id: 'person-1',
    firstname: 'Magnus',
    lastname: 'Carlsen',
    federation: 'NOR',
    birthday: '1990-11-30',
    gender: Gender.MALE,
    accounts: []
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ChessPlayerCardComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ fallbackLang: 'en', lang: 'en' })
      ]
    }).compileComponents();

    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      chess: {
        event: { federation: 'Federation', birthday: 'Birthday' },
        platform: { FIDE: 'Fide' },
        person: { 'view-person': 'View Person' }
      }
    });
    translate.use('en');

    fixture = TestBed.createComponent(ChessPlayerCardComponent);
    fixture.componentRef.setInput('player', magnus);
    fixture.componentRef.setInput('accounts', [
      {
        id: 'acc-1',
        platformId: '1503014',
        name: 'Magnus Carlsen',
        username: 'MagnusCarlsen',
        platform: ChessPlatform.FIDE,
        url: 'https://ratings.fide.com/profile/1503014'
      }
    ]);
    fixture.detectChanges();
  });

  it('should render View Person link and platform account buttons', () => {
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Magnus Carlsen');
    expect(text).toContain('View Person');
    expect(text).toContain('Fide');

    const linkDe = fixture.debugElement.query(By.directive(RouterLink));
    expect(linkDe).not.toBeNull();
    const routerLink = linkDe.injector.get(RouterLink);
    expect(routerLink.urlTree?.toString()).toBe('/chess/persons/person-1');
  });
});
