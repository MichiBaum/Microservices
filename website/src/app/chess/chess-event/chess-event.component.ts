import {ChangeDetectionStrategy, Component, computed, DestroyRef, inject, OnInit, Signal, signal, WritableSignal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {ActivatedRoute} from '@angular/router';
import {CardModule} from "primeng/card";
import {Button} from "primeng/button";
import {Tag} from "primeng/tag";
import {RouterNavigationService} from "../../core/services/router-navigation.service";
import {TranslateModule} from "@ngx-translate/core";
import {TableModule} from "primeng/table";
import {ChessEventParticipantsComponent} from "./chess-event-participants/chess-event-participants.component";
import {ChessEventGamesComponent} from "./chess-event-games/chess-event-games.component";
import {DividerModule} from "primeng/divider";
import {TabsModule} from "primeng/tabs";
import {ChessEvent} from "../../core/models/chess/chess.models";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {
  faBuilding,
  faCalendarAlt,
  faChessBoard,
  faClock,
  faExternalLinkAlt,
  faGlobe,
  faLocationDot
} from "@fortawesome/free-solid-svg-icons";

@Component({
  selector: 'app-chess-events',
  imports: [
    CardModule,
    Button,
    Tag,
    TranslateModule,
    TableModule,
    ChessEventParticipantsComponent,
    ChessEventGamesComponent,
    DividerModule,
    TabsModule,
    FaIconComponent
  ],
  templateUrl: './chess-event.component.html',
  styleUrl: './chess-event.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessEventComponent implements OnInit {
  protected readonly faCalendarAlt = faCalendarAlt;
  protected readonly faLocationDot = faLocationDot;
  protected readonly faBuilding = faBuilding;
  protected readonly faGlobe = faGlobe;
  protected readonly faClock = faClock;
  protected readonly faChessBoard = faChessBoard;
  protected readonly faExternalLinkAlt = faExternalLinkAlt;

  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private readonly navigationService = inject(RouterNavigationService);

  event: WritableSignal<ChessEvent | undefined> = signal(undefined);

  categories: Signal<string> = computed(() => {
    const event = this.event();
    if (event == undefined) {
      return "";
    }
    return event.categories.map(value => value.title).join(", ");
  });

  gamesTabDisabled = signal(true);

  ngOnInit(): void {
    this.route.data
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(({ event }) => {
        this.event.set(event);
      });
  }

  openEvent() {
    const event = this.event();
    if (event?.url) {
      this.navigationService.open(event.url);
    }
  }

  openOrganizer() {
    const organizerUrl = this.event()?.organizer?.url;
    if (organizerUrl) {
      this.navigationService.open(organizerUrl);
    }
  }
}
