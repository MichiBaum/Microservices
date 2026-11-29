import {ChangeDetectionStrategy, Component, computed, input, model, signal, viewChild} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {FaIconComponent} from '@fortawesome/angular-fontawesome';
import {faTrash, faUserPlus, faUsers} from '@fortawesome/free-solid-svg-icons';
import {AutoComplete, AutoCompleteCompleteEvent, AutoCompleteSelectEvent} from 'primeng/autocomplete';
import {Button} from 'primeng/button';
import {FloatLabel} from 'primeng/floatlabel';
import {ChessPlatform, Person} from '../../core/models/chess/chess.models';
import {GenderIconPipe} from '../../core/pipes/gender-icon.pipe';

@Component({
  selector: 'app-event-players',
  imports: [
    AutoComplete,
    Button,
    GenderIconPipe,
    FaIconComponent,
    FloatLabel,
    FormsModule
  ],
  templateUrl: './event-players.component.html',
  styleUrl: './event-players.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class EventPlayersComponent {
  private readonly autoComplete = viewChild(AutoComplete);

  readonly allPersons = input<Person[]>([]);
  readonly loading = input<boolean>(false);
  readonly selectedParticipants = model<Person[]>([]);

  readonly searchQuery = signal<string | Person | null>(null);
  readonly suggestions = signal<Person[]>([]);

  readonly selectedIds = computed(() => new Set(this.selectedParticipants().map(person => person.id)));
  readonly availablePersons = computed(() => {
    const ids = this.selectedIds();
    return this.allPersons().filter(person => !ids.has(person.id));
  });

  protected readonly faUsers = faUsers;
  protected readonly faUserPlus = faUserPlus;
  protected readonly faTrash = faTrash;

  readonly formatPersonLabel = (person: Person | string | null | undefined): string => {
    if (!person || typeof person === 'string') {
      return person ?? '';
    }
    return `${person.firstname} ${person.lastname}`.trim();
  };

  getFideId(person: Person): string | undefined {
    return person.accounts?.find(account => account.platform === ChessPlatform.FIDE)?.platformId;
  }

  filterPlayers(event: AutoCompleteCompleteEvent): void {
    const query = (event.query ?? '').trim().toLowerCase();
    const candidates = this.availablePersons();

    if (!query) {
      this.suggestions.set(candidates);
      return;
    }

    const filtered = candidates.filter(person => this.matchesQuery(person, query));
    this.suggestions.set(filtered);
  }

  onPlayerSelected(event: AutoCompleteSelectEvent): void {
    const person = event.value as Person | undefined;
    if (!person?.id) {
      return;
    }

    if (!this.selectedIds().has(person.id)) {
      this.selectedParticipants.update(list => [...list, person]);
    }

    this.searchQuery.set(null);
    this.suggestions.set([]);
    this.autoComplete()?.clear();
  }

  removeParticipant(personId: string): void {
    this.selectedParticipants.update(list => list.filter(person => person.id !== personId));
  }

  clearAll(): void {
    this.selectedParticipants.set([]);
  }

  private matchesQuery(person: Person, query: string): boolean {
    const firstLast = `${person.firstname} ${person.lastname}`.toLowerCase();
    const lastFirst = `${person.lastname} ${person.firstname}`.toLowerCase();
    const federation = (person.federation ?? '').toLowerCase();
    const fideId = (this.getFideId(person) ?? '').toLowerCase();

    return (
      firstLast.includes(query) ||
      lastFirst.includes(query) ||
      federation.includes(query) ||
      fideId.includes(query)
    );
  }
}
