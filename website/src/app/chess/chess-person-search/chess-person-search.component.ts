import {ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from "@angular/core/rxjs-interop";
import {Card} from "primeng/card";
import {Button} from "primeng/button";
import {FloatLabel} from "primeng/floatlabel";
import {FormControl, FormGroup, FormsModule, ReactiveFormsModule} from "@angular/forms";
import {InputText} from "primeng/inputtext";
import {TranslatePipe} from "@ngx-translate/core";
import {EventIconPipe} from "../../core/pipes/gender-icon.pipe";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faBirthdayCake, faGlobe} from "@fortawesome/free-solid-svg-icons";
import {Person, SearchPerson} from "../../core/models/chess/chess.models";
import {ChessService} from "../../core/api-services/chess.service";
import {ActivatedRoute, Router, RouterLink} from "@angular/router";

@Component({
  selector: 'app-chess-person-search',
  imports: [
    Card,
    Button,
    FloatLabel,
    FormsModule,
    InputText,
    ReactiveFormsModule,
    TranslatePipe,
    EventIconPipe,
    FaIconComponent,
    RouterLink
  ],
  templateUrl: './chess-person-search.component.html',
  styleUrl: './chess-person-search.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessPersonSearchComponent implements OnInit {
  protected readonly faGlobe = faGlobe;
  protected readonly faBirthdayCake = faBirthdayCake;

  private readonly chessService = inject(ChessService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  persons = signal<Person[]>([]);
  hasSearched = signal(false);
  isLoading = signal(false);

  searchForm: FormGroup = new FormGroup({
    firstname: new FormControl<string>({
      value: '',
      disabled: false
    }, []),
    lastname: new FormControl<string>({
      value: '',
      disabled: false
    }, [])
  });

  ngOnInit(): void {
    this.route.queryParams.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params => {
      const firstname = params['firstname'] ?? '';
      const lastname = params['lastname'] ?? '';
      this.searchForm.controls['firstname'].setValue(firstname);
      this.searchForm.controls['lastname'].setValue(lastname);
      if (firstname || lastname) {
        this.executeSearch(firstname, lastname);
      } else {
        this.persons.set([]);
        this.hasSearched.set(false);
      }
    });
  }

  search() {
    if (!this.searchForm.valid) {
      return;
    }
    const firstname: string = (this.searchForm.controls['firstname'].value ?? '').trim();
    const lastname: string = (this.searchForm.controls['lastname'].value ?? '').trim();

    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        ...(firstname && {firstname}),
        ...(lastname && {lastname})
      },
      queryParamsHandling: 'replace'
    });

    if (!firstname && !lastname) {
      this.persons.set([]);
      this.hasSearched.set(false);
      return;
    }

    this.executeSearch(firstname, lastname);
  }

  private executeSearch(firstname: string, lastname: string) {
    const searchPerson: SearchPerson = {firstname, lastname};
    this.isLoading.set(true);
    this.hasSearched.set(true);
    this.chessService.searchPersons(searchPerson)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: persons => {
          this.persons.set(persons);
          this.isLoading.set(false);
        },
        error: () => {
          this.persons.set([]);
          this.isLoading.set(false);
        }
      });
  }
}
