import {ChangeDetectionStrategy, Component, inject, input} from '@angular/core';
import {RouterLink} from "@angular/router";
import {Card} from "primeng/card";
import {Button} from "primeng/button";
import {Account, Gender, Person} from "../../../core/models/chess/chess.models";
import {TranslatePipe} from "@ngx-translate/core";
import {RouterNavigationService} from "../../../core/services/router-navigation.service";
import {GenderIconPipe} from "../../../core/pipes/gender-icon.pipe";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faBirthdayCake, faGlobe} from "@fortawesome/free-solid-svg-icons";

@Component({
  selector: 'app-chess-player-card',
  imports: [
    Card,
    Button,
    RouterLink,
    TranslatePipe,
    GenderIconPipe,
    FaIconComponent
  ],
  templateUrl: './chess-player-card.component.html',
  styleUrl: './chess-player-card.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessPlayerCardComponent {
  protected readonly faGlobe = faGlobe;
  protected readonly faBirthdayCake = faBirthdayCake;
  protected readonly Gender = Gender;

  private readonly navigationService = inject(RouterNavigationService);

  readonly player = input<Person>();
  readonly accounts = input<Account[]>();

  openAccount(account: Account) {
    this.navigationService.open(account.url);
  }

}
