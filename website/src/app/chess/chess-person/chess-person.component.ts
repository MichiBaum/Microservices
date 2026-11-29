import {ChangeDetectionStrategy, Component, computed, inject, signal, WritableSignal} from '@angular/core';
import {ActivatedRoute, RouterLink} from "@angular/router";
import {rxResource, takeUntilDestroyed} from "@angular/core/rxjs-interop";
import {of} from "rxjs";
import {Card} from "primeng/card";
import {Button} from "primeng/button";
import {TranslatePipe} from "@ngx-translate/core";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faBirthdayCake, faBuilding, faCalendarAlt, faGlobe, faLocationDot} from "@fortawesome/free-solid-svg-icons";
import {ChessService} from "../../core/api-services/chess.service";
import {Account, ChessEvent, Person} from "../../core/models/chess/chess.models";
import {RouterNavigationService} from "../../core/services/router-navigation.service";
import {EventIconPipe} from "../../core/pipes/gender-icon.pipe";

@Component({
  selector: 'app-chess-person',
  imports: [
    Card,
    Button,
    RouterLink,
    TranslatePipe,
    FaIconComponent,
    EventIconPipe
  ],
  templateUrl: './chess-person.component.html',
  styleUrl: './chess-person.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessPersonComponent {
  protected readonly faGlobe = faGlobe;
  protected readonly faBirthdayCake = faBirthdayCake;
  protected readonly faCalendarAlt = faCalendarAlt;
  protected readonly faLocationDot = faLocationDot;
  protected readonly faBuilding = faBuilding;

  private readonly route = inject(ActivatedRoute);
  private readonly chessService = inject(ChessService);
  private readonly navigationService = inject(RouterNavigationService);

  person: WritableSignal<Person | undefined> = signal(undefined);

  eventsResource = rxResource({
    params: () => ({id: this.person()?.id}),
    stream: (param) => {
      const id = param.params.id;
      if (!id) {
        return of([] as ChessEvent[]);
      }
      return this.chessService.personEvents(id);
    },
    defaultValue: [] as ChessEvent[]
  });

  sortedEvents = computed(() => {
    const events = this.eventsResource.value() ?? [];
    return this.chessService.sortEvents([...events]);
  });

  constructor() {
    this.route.data.pipe(takeUntilDestroyed()).subscribe(({person}) => {
      this.person.set(person);
    });
  }

  categoriesLabel(event: ChessEvent): string {
    return event.categories.map(category => category.title).join(', ');
  }

  openAccount(account: Account) {
    this.navigationService.open(account.url);
  }
}
