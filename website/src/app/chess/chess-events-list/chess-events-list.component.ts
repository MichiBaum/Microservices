import {ChangeDetectionStrategy, Component, computed, inject, signal, Signal} from '@angular/core';
import {ChessService} from "../../core/api-services/chess.service";
import {CardModule} from "primeng/card";
import {RouterLink} from "@angular/router";
import {TimelineModule} from "primeng/timeline";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {ScrollTopModule} from "primeng/scrolltop";
import {EventIconPipe} from "../../core/pipes/event-icon.pipe";
import {EventIconColorPipe} from "../../core/pipes/event-icon-color.pipe";
import {rxResource} from "@angular/core/rxjs-interop";
import {Fieldset} from "primeng/fieldset";
import {TranslatePipe} from "@ngx-translate/core";
import {MultiSelect} from "primeng/multiselect";
import {FormsModule} from "@angular/forms";
import {
  ChessEventCategoryWithEvents,
  EventMode,
  TimeControlCategory
} from "../../core/models/chess/chess.models";
import {faCalendarAlt, faFilter} from "@fortawesome/free-solid-svg-icons";

@Component({
  selector: 'app-chess-events-list',
  imports: [
    CardModule,
    RouterLink,
    TimelineModule,
    FaIconComponent,
    ScrollTopModule,
    EventIconPipe,
    EventIconColorPipe,
    Fieldset,
    TranslatePipe,
    MultiSelect,
    FormsModule
  ],
  templateUrl: './chess-events-list.component.html',
  styleUrl: './chess-events-list.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessEventsListComponent {
  protected readonly faFilter = faFilter;
  protected readonly faCalendarAlt = faCalendarAlt;

  private readonly chessService = inject(ChessService);

  readonly categories = rxResource({
    stream: () => this.chessService.eventCategoriesWithEvents(),
    defaultValue: []
  });

  readonly eventModes = Object.values(EventMode);
  readonly timeControlOptions = Object.values(TimeControlCategory);

  readonly selectedYears = signal<string[]>([]);
  readonly selectedModes = signal<EventMode[]>([]);
  readonly selectedTimeControls = signal<TimeControlCategory[]>([]);

  readonly categoriesAndEventsSorted = computed<ChessEventCategoryWithEvents[]>(() => {
    const categories = this.categories.value();
    const yearsSelected = this.selectedYears();
    const modesSelected = this.selectedModes();
    const timeControlsSelected = this.selectedTimeControls();

    return [...categories]
      .sort((a, b) => a.title.localeCompare(b.title))
      .map(category => {
        const filteredEvents = (category.events ?? []).filter(event => {
          if (yearsSelected.length > 0) {
            const eventYear = event.dateFrom?.substring(0, 4);
            if (eventYear && !yearsSelected.includes(eventYear)) {
              return false;
            }
          }
          if (modesSelected.length > 0 && !modesSelected.includes(event.eventMode)) {
            return false;
          }
          if (
            timeControlsSelected.length > 0 &&
            !(event.timeControlCategories ?? []).some(tc => timeControlsSelected.includes(tc))
          ) {
            return false;
          }
          return true;
        });
        return {
          ...category,
          events: this.chessService.sortEvents(filteredEvents)
        };
      });
  });

  readonly totalEvents = computed(() => {
    const uniqueIds = new Set(
      this.categoriesAndEventsSorted()
        .flatMap(c => c.events ?? [])
        .map(e => e.id)
        .filter((id): id is string => id !== undefined)
    );
    return uniqueIds.size;
  });

  readonly years: Signal<string[]> = computed(() => {
    const categories = this.categories.value();
    const uniqueYears = new Set<string>();
    for (const category of categories) {
      for (const event of category.events ?? []) {
        const year = event.dateFrom?.substring(0, 4);
        if (year) {
          uniqueYears.add(year);
        }
      }
    }
    return [...uniqueYears].sort((a, b) => b.localeCompare(a));
  });
}
