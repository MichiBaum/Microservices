import {ChangeDetectionStrategy, Component, computed, inject, input, signal} from '@angular/core';
import {CardModule} from "primeng/card";
import {TranslateModule} from "@ngx-translate/core";
import {Account, ChessEvent, ChessPlatform, Person} from "../../../core/models/chess/chess.models";
import {rxResource} from "@angular/core/rxjs-interop";
import {of} from "rxjs";
import {ChessService} from "../../../core/api-services/chess.service";
import {ChessPlayerCardComponent} from "../chess-player-card/chess-player-card.component";
import {FormsModule} from "@angular/forms";
import {RadioButton} from "primeng/radiobutton";
import {Fieldset} from "primeng/fieldset";
import {parseLocalDate} from "../../../core/utils/chess-date.util";

const PLATFORM_DISPLAY_ORDER: Record<ChessPlatform, number> = {
  [ChessPlatform.FIDE]: 0,
  [ChessPlatform.CHESSCOM]: 1,
  [ChessPlatform.LICHESS]: 2,
  [ChessPlatform.FREESTYLE]: 3,
};

@Component({
  selector: 'app-chess-event-participants',
  imports: [
    CardModule,
    TranslateModule,
    ChessPlayerCardComponent,
    FormsModule,
    RadioButton,
    Fieldset
  ],
  templateUrl: './chess-event-participants.component.html',
  styleUrl: './chess-event-participants.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessEventParticipantsComponent {
  private readonly chessService = inject(ChessService);

  readonly event = input<ChessEvent>();
  protected readonly participants = rxResource({
    params: () => ({eventId: this.event()?.id}),
    stream: (params) => {
      const eventId = params.params.eventId;
      if (eventId == undefined) {
        return of([]);
      }
      return this.chessService.eventParticipants(eventId);
    },
    defaultValue: []
  });

  readonly sortedParticipants = computed(() => {
    const list = this.participants.value();
    const sortBy = this.selectedSort();
    return this.sortParticipants(list, sortBy);
  });

  readonly sortOptions: SortBy[] = [
    {name: 'chess.event.sort.firstname', value: SortByValue.firstname},
    {name: 'chess.event.sort.lastname', value: SortByValue.lastname},
    {name: 'chess.event.sort.federation', value: SortByValue.federation},
    {name: 'chess.event.sort.birthday', value: SortByValue.birthday}
  ];
  readonly selectedSort = signal<SortByValue>(SortByValue.lastname);

  participantAccounts(participant: Person): Account[] {
    return [...(participant.accounts ?? [])].sort(
      (a, b) => (PLATFORM_DISPLAY_ORDER[a.platform] ?? 99) - (PLATFORM_DISPLAY_ORDER[b.platform] ?? 99)
    );
  }

  sortParticipants(participants: Person[], value: SortByValue): Person[] {
    const copy = [...participants];
    switch (value) {
      case SortByValue.federation:
        return copy.sort((a, b) => (a.federation || '').localeCompare(b.federation || ''));
      case SortByValue.firstname:
        return copy.sort((a, b) => a.firstname.localeCompare(b.firstname));
      case SortByValue.lastname:
        return copy.sort((a, b) => a.lastname.localeCompare(b.lastname));
      case SortByValue.birthday:
        return copy.sort((a, b) => {
          const dateA = parseLocalDate(a.birthday)?.getTime() ?? 0;
          const dateB = parseLocalDate(b.birthday)?.getTime() ?? 0;
          return dateB - dateA;
        });
      default:
        return copy;
    }
  }
}

interface SortBy {
  name: string;
  value: SortByValue;
}

enum SortByValue {
  firstname = 'firstname',
  lastname = 'lastname',
  federation = 'federation',
  birthday = 'birthday'
}
