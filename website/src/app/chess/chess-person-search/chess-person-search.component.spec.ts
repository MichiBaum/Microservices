import { describe, it, expect, beforeEach, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter, Router } from '@angular/router';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { BehaviorSubject, of } from 'rxjs';
import { ChessPersonSearchComponent } from './chess-person-search.component';
import { ChessService } from '../../core/api-services/chess.service';
import { Gender, Person } from '../../core/models/chess/chess.models';

describe('ChessPersonSearchComponent', () => {
  let component: ChessPersonSearchComponent;
  let fixture: ComponentFixture<ChessPersonSearchComponent>;
  let queryParams$: BehaviorSubject<Record<string, string>>;
  let chessServiceMock: { searchPersons: ReturnType<typeof vi.fn> };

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
    queryParams$ = new BehaviorSubject<Record<string, string>>({});
    chessServiceMock = {
      searchPersons: vi.fn().mockReturnValue(of([magnus]))
    };

    await TestBed.configureTestingModule({
      imports: [ChessPersonSearchComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({ fallbackLang: 'en', lang: 'en' }),
        { provide: ActivatedRoute, useValue: { queryParams: queryParams$.asObservable() } },
        { provide: ChessService, useValue: chessServiceMock }
      ]
    }).compileComponents();

    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      general: {
        search: 'Search',
        searching: 'Searching',
        firstname: 'Firstname',
        lastname: 'Lastname'
      },
      chess: {
        event: { federation: 'Federation', birthday: 'Birthday' },
        person: {
          'view-person': 'View Person',
          search: {
            prompt: 'Enter a first name or last name to search for chess players.',
            'no-results': 'No players found matching your search.'
          }
        }
      }
    });
    translate.use('en');

    fixture = TestBed.createComponent(ChessPersonSearchComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should show prompt before any search is performed', () => {
    expect(component.hasSearched()).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Enter a first name or last name to search for chess players.');
  });

  it('should search persons on submit and display result card linking to person page', () => {
    const router = TestBed.inject(Router);
    const navigateSpy = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    component.searchForm.setValue({ firstname: 'Magnus', lastname: 'Carlsen' });
    component.search();
    fixture.detectChanges();

    expect(navigateSpy).toHaveBeenCalled();
    expect(chessServiceMock.searchPersons).toHaveBeenCalledWith({
      firstname: 'Magnus',
      lastname: 'Carlsen'
    });
    expect(fixture.nativeElement.textContent).toContain('Magnus Carlsen');
    expect(fixture.nativeElement.textContent).toContain('View Person');
  });

  it('should show no-results message when search returns empty', () => {
    chessServiceMock.searchPersons.mockReturnValue(of([]));
    component.searchForm.setValue({ firstname: 'Unknown', lastname: '' });
    component.search();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('No players found matching your search.');
  });
});
