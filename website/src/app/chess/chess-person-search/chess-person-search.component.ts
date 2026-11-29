import {ChangeDetectionStrategy, Component, computed, effect, inject} from '@angular/core';
import {rxResource, toSignal} from "@angular/core/rxjs-interop";
import {Card} from "primeng/card";
import {Button} from "primeng/button";
import {FloatLabel} from "primeng/floatlabel";
import {FormControl, FormGroup, ReactiveFormsModule} from "@angular/forms";
import {InputText} from "primeng/inputtext";
import {TranslatePipe} from "@ngx-translate/core";
import {Person} from "../../core/models/chess/chess.models";
import {ChessService} from "../../core/api-services/chess.service";
import {ActivatedRoute, Params, Router} from "@angular/router";
import {catchError, of} from "rxjs";
import {ChessPlayerCardComponent} from "../chess-event/chess-player-card/chess-player-card.component";

@Component({
  selector: 'app-chess-person-search',
  imports: [
    Card,
    Button,
    FloatLabel,
    InputText,
    ReactiveFormsModule,
    TranslatePipe,
    ChessPlayerCardComponent
  ],
  templateUrl: './chess-person-search.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessPersonSearchComponent {
  private readonly chessService = inject(ChessService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  private readonly queryParams = toSignal(this.route.queryParams, {initialValue: {} as Params});

  readonly searchCriteria = computed(() => {
    const params = this.queryParams();
    return {
      firstname: String(params['firstname'] ?? '').trim(),
      lastname: String(params['lastname'] ?? '').trim()
    };
  });

  readonly hasSearched = computed(() => {
    const {firstname, lastname} = this.searchCriteria();
    return firstname.length > 0 || lastname.length > 0;
  });

  readonly searchResource = rxResource({
    params: () => this.searchCriteria(),
    stream: ({params}) => {
      if (!params.firstname && !params.lastname) {
        return of([] as Person[]);
      }
      return this.chessService.searchPersons(params)
        .pipe(catchError(() => of([] as Person[])));
    },
    defaultValue: [] as Person[]
  });

  readonly persons = computed(() => this.searchResource.hasValue() ? this.searchResource.value() : []);
  readonly isLoading = computed(() => this.searchResource.isLoading());

  readonly searchForm = new FormGroup({
    firstname: new FormControl<string>('', {nonNullable: true}),
    lastname: new FormControl<string>('', {nonNullable: true})
  });

  constructor() {
    effect(() => {
      const {firstname, lastname} = this.searchCriteria();
      this.searchForm.patchValue({firstname, lastname}, {emitEvent: false});
    });
  }

  search(): void {
    if (!this.searchForm.valid) {
      return;
    }
    const firstname = this.searchForm.controls.firstname.value.trim();
    const lastname = this.searchForm.controls.lastname.value.trim();
    const current = this.searchCriteria();

    if (firstname === current.firstname && lastname === current.lastname) {
      if (firstname || lastname) {
        this.searchResource.reload();
      }
      return;
    }

    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        ...(firstname && {firstname}),
        ...(lastname && {lastname})
      },
      queryParamsHandling: 'replace'
    });
  }
}
