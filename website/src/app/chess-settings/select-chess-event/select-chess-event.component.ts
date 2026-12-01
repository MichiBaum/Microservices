import {ChangeDetectionStrategy, Component, inject, input, OnInit, output} from '@angular/core';
import {TableModule} from "primeng/table";
import {ChessEvent, ChessEventCategory} from "../../core/models/chess/chess.models";
import {InputTextModule} from "primeng/inputtext";
import {FormsModule} from "@angular/forms";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faCheck, faXmark} from "@fortawesome/free-solid-svg-icons";
import {ConfirmDialogModule} from "primeng/confirmdialog";
import {FilterService, SelectItem} from "primeng/api";
import {EventCategoriesPipe} from "../../core/pipes/event-categories.pipe";

@Component({
  selector: 'app-select-chess-event',
  imports: [
    TableModule,
    InputTextModule,
    FormsModule,
    FaIconComponent,
    ConfirmDialogModule,
    EventCategoriesPipe
  ],
  templateUrl: './select-chess-event.component.html',
  styleUrl: './select-chess-event.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class SelectChessEventComponent implements OnInit {
  private readonly filterService = inject(FilterService);

  readonly events = input<ChessEvent[]>([]);

  readonly selectedEvent = input<ChessEvent | undefined>();
  readonly selectedEventChange = output<ChessEvent | undefined>();

  matchModeOptions: SelectItem[] = [];
  eventCategoryFilterName = 'anyEventCategoryLike';
  eventUrlFilterName = 'eventUrlPresent';

  ngOnInit(): void {
    this.filterService.register(this.eventCategoryFilterName, (value: unknown, filter: unknown): boolean => {
      if (filter === undefined || filter === null || String(filter).trim() === '') { return true; }
      if (!Array.isArray(value)) { return false; }

      const eventCategories = value as ChessEventCategory[];
      const filterText = String(filter).toLowerCase();
      return eventCategories.some(cat => cat.title.toLowerCase().includes(filterText));
    });
    this.filterService.register(this.eventUrlFilterName, (value: unknown, filter: unknown): boolean => {
      if (filter === undefined || filter === null) { return true; }
      const valueEmpty = value === undefined || value === null || value === '';
      return filter ? !valueEmpty : valueEmpty;
    });
    this.matchModeOptions = [
      { label: 'Any Event Category Like', value: this.eventCategoryFilterName },
      { label: 'Event Url Present', value: this.eventUrlFilterName }
    ];
  }

  getIcon(url: string | null | undefined) {
    if (!url) {
      return faXmark;
    }
    return faCheck;
  }

  getColor(url: string | null | undefined) {
    if (!url) {
      return "color: #b91c1c";
    }
    return "color: #15803d";
  }
}
