import {ChangeDetectionStrategy, Component, input} from '@angular/core';
import {RouterLink} from '@angular/router';
import {Card} from 'primeng/card';
import {Button} from 'primeng/button';
import {Tag} from 'primeng/tag';
import {TranslatePipe} from '@ngx-translate/core';
import {FaIconComponent} from '@fortawesome/angular-fontawesome';
import {faBuilding, faCalendarAlt, faGlobe, faLocationDot} from '@fortawesome/free-solid-svg-icons';
import {ChessEventSummary} from '../../core/models/chess/chess.models';
import {EventCategoriesPipe} from '../../core/pipes/event-categories.pipe';

@Component({
  selector: 'app-chess-event-card',
  imports: [
    Card,
    Button,
    Tag,
    RouterLink,
    TranslatePipe,
    FaIconComponent,
    EventCategoriesPipe
  ],
  templateUrl: './chess-event-card.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessEventCardComponent {
  protected readonly faBuilding = faBuilding;
  protected readonly faGlobe = faGlobe;
  protected readonly faLocationDot = faLocationDot;
  protected readonly faCalendarAlt = faCalendarAlt;

  readonly event = input.required<ChessEventSummary>();
}
