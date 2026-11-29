import { describe, it, expect, beforeEach } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { AutoCompleteCompleteEvent, AutoCompleteSelectEvent } from 'primeng/autocomplete';
import { ChessPlatform, Gender, Person } from '../../core/models/chess/chess.models';
import { EventPlayersComponent } from './event-players.component';

describe('EventPlayersComponent', () => {
  let fixture: ComponentFixture<EventPlayersComponent>;
  let component: EventPlayersComponent;

  const magnus: Person = {
    id: 'p-1',
    firstname: 'Magnus',
    lastname: 'Carlsen',
    federation: 'NOR',
    birthday: '1990-11-30',
    gender: Gender.MALE,
    accounts: [
      {
        id: 'a-1',
        platformId: '1503014',
        name: 'Magnus Carlsen',
        username: 'MagnusCarlsen',
        platform: ChessPlatform.FIDE,
        url: 'https://ratings.fide.com/profile/1503014'
      }
    ]
  };

  const judit: Person = {
    id: 'p-2',
    firstname: 'Judit',
    lastname: 'Polgar',
    federation: 'HUN',
    birthday: '1976-07-23',
    gender: Gender.FEMALE,
    accounts: [
      {
        id: 'a-2',
        platformId: '700070',
        name: 'Judit Polgar',
        username: 'JuditPolgar',
        platform: ChessPlatform.FIDE,
        url: 'https://ratings.fide.com/profile/700070'
      }
    ]
  };

  const hikaru: Person = {
    id: 'p-3',
    firstname: 'Hikaru',
    lastname: 'Nakamura',
    federation: 'USA',
    gender: Gender.MALE,
    accounts: [
      {
        id: 'a-3',
        platformId: '2016192',
        name: 'Hikaru Nakamura',
        username: 'Hikaru',
        platform: ChessPlatform.CHESSCOM,
        url: 'https://www.chess.com/member/hikaru'
      }
    ]
  };

  const completeEvent = (query: string): AutoCompleteCompleteEvent => ({
    originalEvent: new Event('input'),
    query
  });

  const selectEvent = (value: Person): AutoCompleteSelectEvent => ({
    originalEvent: new Event('click'),
    value
  });

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [EventPlayersComponent],
      providers: [provideAnimationsAsync()]
    }).compileComponents();

    fixture = TestBed.createComponent(EventPlayersComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('allPersons', [magnus, judit, hikaru]);
    fixture.detectChanges();
  });

  it('should filter by full name in either order, federation, and FIDE platformId', () => {
    component.filterPlayers(completeEvent('Magnus Carlsen'));
    expect(component.suggestions()).toEqual([magnus]);

    component.filterPlayers(completeEvent('Carlsen Magnus'));
    expect(component.suggestions()).toEqual([magnus]);

    component.filterPlayers(completeEvent('hun'));
    expect(component.suggestions()).toEqual([judit]);

    component.filterPlayers(completeEvent('700070'));
    expect(component.suggestions()).toEqual([judit]);

    // Non-FIDE platformId should not match as a FIDE ID
    component.filterPlayers(completeEvent('2016192'));
    expect(component.suggestions()).toEqual([]);
  });

  it('should return all unselected candidates when query is empty', () => {
    fixture.componentRef.setInput('selectedParticipants', [judit]);
    fixture.detectChanges();

    component.filterPlayers(completeEvent('   '));
    expect(component.suggestions()).toEqual([magnus, hikaru]);
  });

  it('should exclude already selected participants from suggestions', () => {
    component.onPlayerSelected(selectEvent(magnus));

    component.filterPlayers(completeEvent('Magnus'));
    expect(component.suggestions()).toEqual([]);
  });

  it('should add a selected player immutably, prevent duplicates, and reset search state', () => {
    const initialList = component.selectedParticipants();

    component.onPlayerSelected(selectEvent(magnus));
    expect(component.selectedParticipants()).toEqual([magnus]);
    expect(component.selectedParticipants()).not.toBe(initialList);
    expect(component.searchQuery()).toBeNull();
    expect(component.suggestions()).toEqual([]);

    // Selecting the same player again should be a no-op
    component.onPlayerSelected(selectEvent(magnus));
    expect(component.selectedParticipants()).toEqual([magnus]);
  });

  it('should remove a single participant and clear all participants immutably', () => {
    fixture.componentRef.setInput('selectedParticipants', [magnus, judit, hikaru]);
    fixture.detectChanges();

    component.removeParticipant(judit.id);
    expect(component.selectedParticipants()).toEqual([magnus, hikaru]);

    component.clearAll();
    expect(component.selectedParticipants()).toEqual([]);
  });

  it('should render selected players count, metadata, and accessible remove buttons', () => {
    fixture.componentRef.setInput('selectedParticipants', [magnus]);
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Selected Players (1)');
    expect(text).toContain('Magnus Carlsen');
    expect(text).toContain('Federation: NOR');
    expect(text).toContain('FIDE ID: 1503014');
    expect(text).toContain('Birthday: 1990-11-30');

    const removeBtn = fixture.nativeElement.querySelector('button[aria-label="Remove Magnus Carlsen"]') as HTMLButtonElement | null;
    expect(removeBtn).not.toBeNull();
    removeBtn?.click();
    fixture.detectChanges();

    expect(component.selectedParticipants()).toEqual([]);
    expect(fixture.nativeElement.textContent).toContain('Selected Players (0)');
  });
});
