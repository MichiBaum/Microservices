import {ChangeDetectionStrategy, Component, computed, inject} from '@angular/core';
import {ActivatedRoute} from "@angular/router";
import {rxResource, toSignal} from "@angular/core/rxjs-interop";
import {map, of} from "rxjs";
import {Card} from "primeng/card";
import {Button} from "primeng/button";
import {TranslatePipe} from "@ngx-translate/core";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faBirthdayCake, faGlobe} from "@fortawesome/free-solid-svg-icons";
import {ChessService} from "../../core/api-services/chess.service";
import {Account, ChessEventSummary, Gender, Person} from "../../core/models/chess/chess.models";
import {RouterNavigationService} from "../../core/services/router-navigation.service";
import {GenderIconPipe} from "../../core/pipes/gender-icon.pipe";
import {ChessEventCardComponent} from "../chess-event-card/chess-event-card.component";

@Component({
  selector: 'app-chess-person',
  imports: [
    Card,
    Button,
    TranslatePipe,
    FaIconComponent,
    GenderIconPipe,
    ChessEventCardComponent
  ],
  templateUrl: './chess-person.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessPersonComponent {
  protected readonly faGlobe = faGlobe;
  protected readonly faBirthdayCake = faBirthdayCake;
  protected readonly Gender = Gender;

  private readonly route = inject(ActivatedRoute);
  private readonly chessService = inject(ChessService);
  private readonly navigationService = inject(RouterNavigationService);

  readonly person = toSignal(
    this.route.data.pipe(map(({person}) => person as Person | undefined))
  );

  readonly eventsResource = rxResource({
    params: () => ({id: this.person()?.id}),
    stream: ({params}) => {
      if (!params.id) {
        return of([] as ChessEventSummary[]);
      }
      return this.chessService.personEvents(params.id);
    },
    defaultValue: [] as ChessEventSummary[]
  });

  readonly sortedEvents = computed(() => {
    const events = this.eventsResource.hasValue() ? this.eventsResource.value() : [];
    return this.chessService.sortEvents(events);
  });

  openAccount(account: Account): void {
    this.navigationService.open(account.url);
  }
}
