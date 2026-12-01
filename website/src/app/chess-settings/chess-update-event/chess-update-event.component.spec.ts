import { describe, it, expect, beforeEach, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { ChessUpdateEventComponent } from './chess-update-event.component';
import { ChessService } from '../../core/api-services/chess.service';
import { UserConfirmationService } from '../../core/services/user-confirmation.service';
import { EventMode, GameVariant } from '../../core/models/chess/chess.models';

describe('ChessUpdateEventComponent', () => {
  let component: ChessUpdateEventComponent;
  let fixture: ComponentFixture<ChessUpdateEventComponent>;
  let chessServiceMock: {
    events: ReturnType<typeof vi.fn>;
    eventParticipants: ReturnType<typeof vi.fn>;
    eventCategories: ReturnType<typeof vi.fn>;
    eventOrganizers: ReturnType<typeof vi.fn>;
    persons: ReturnType<typeof vi.fn>;
    saveEvent: ReturnType<typeof vi.fn>;
    deleteEvent: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    chessServiceMock = {
      events: vi.fn().mockReturnValue(of([])),
      eventParticipants: vi.fn().mockReturnValue(of([])),
      eventCategories: vi.fn().mockReturnValue(of([])),
      eventOrganizers: vi.fn().mockReturnValue(of([])),
      persons: vi.fn().mockReturnValue(of([])),
      saveEvent: vi.fn().mockReturnValue(of({})),
      deleteEvent: vi.fn().mockReturnValue(of({}))
    };

    await TestBed.configureTestingModule({
      imports: [ChessUpdateEventComponent],
      providers: [
        provideTranslateService({ fallbackLang: 'en', lang: 'en' }),
        { provide: ChessService, useValue: chessServiceMock },
        { provide: UserConfirmationService, useValue: { deleteConfirm: vi.fn() } }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(ChessUpdateEventComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  it('should allow creating an OTB event without organizer or platform', () => {
    component.formGroup.patchValue({
      title: 'Sunday Rapid Open',
      location: 'Winterthur',
      dateFrom: new Date(2025, 8, 14),
      dateTo: new Date(2025, 8, 14),
      eventMode: EventMode.OTB,
      organizer: null,
      platforms: []
    });

    expect(component.formGroup.valid).toBe(true);

    component.save();

    expect(chessServiceMock.saveEvent).toHaveBeenCalledWith('', {
      title: 'Sunday Rapid Open',
      location: 'Winterthur',
      dateFrom: '2025-09-14',
      dateTo: '2025-09-14',
      url: null,
      embedUrl: null,
      internalComment: '',
      eventMode: EventMode.OTB,
      organizerId: null,
      platforms: [],
      timeControlCategories: [],
      variants: [GameVariant.STANDARD],
      categoryIds: [],
      participantsIds: []
    });
  });

  it('should mark formGroup invalid when dateTo is earlier than dateFrom', () => {
    component.formGroup.patchValue({
      title: 'Invalid Date Tournament',
      dateFrom: new Date(2025, 5, 20),
      dateTo: new Date(2025, 5, 19)
    });

    expect(component.formGroup.invalid).toBe(true);
    expect(component.formGroup.errors).toEqual({ dateRangeInvalid: true });

    component.save();
    expect(chessServiceMock.saveEvent).not.toHaveBeenCalled();
  });
});
