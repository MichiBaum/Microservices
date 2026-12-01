import {ChangeDetectionStrategy, Component, computed, inject} from '@angular/core';
import {ChessService} from "../../core/api-services/chess.service";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {Timeline} from "primeng/timeline";
import {RouterLink} from "@angular/router";
import {EventIconPipe} from "../../core/pipes/event-icon.pipe";
import {EventIconColorPipe} from "../../core/pipes/event-icon-color.pipe";
import {EventCategoriesPipe} from "../../core/pipes/event-categories.pipe";
import {rxResource} from "@angular/core/rxjs-interop";

@Component({
  selector: 'app-chess-recent-upcoming-events',
  imports: [
    FaIconComponent,
    Timeline,
    RouterLink,
    EventIconPipe,
    EventIconColorPipe,
    EventCategoriesPipe
  ],
  templateUrl: './chess-recent-upcoming-events.component.html',
  styleUrl: './chess-recent-upcoming-events.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessRecentUpcomingEventsComponent {
  private readonly chessService = inject(ChessService);

  readonly events = rxResource({
    stream: () => this.chessService.eventsRecentUpcoming(),
    defaultValue: []
  });

  readonly eventsSorted = computed(() => {
    return this.chessService.sortEvents(this.events.value());
  });
}
