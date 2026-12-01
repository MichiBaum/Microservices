import {ChangeDetectionStrategy, Component, effect, inject, signal} from '@angular/core';
import {ChessService} from "../../core/api-services/chess.service";
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  ValidatorFn,
  Validators
} from "@angular/forms";
import {
  ChessEvent,
  ChessEventCategory,
  ChessEventOrganizer,
  ChessPlatform,
  EventMode,
  GameVariant,
  Person,
  TimeControlCategory,
  WriteChessEvent
} from "../../core/models/chess/chess.models";
import {Fieldset} from "primeng/fieldset";
import {SelectChessEventComponent} from "../select-chess-event/select-chess-event.component";
import {FloatLabel} from "primeng/floatlabel";
import {DatePicker} from "primeng/datepicker";
import {MultiSelect} from "primeng/multiselect";
import {Button} from "primeng/button";
import {InputText} from "primeng/inputtext";
import {rxResource} from "@angular/core/rxjs-interop";
import {Textarea} from "primeng/textarea";
import {of} from "rxjs";
import {Select} from "primeng/select";
import {TranslatePipe} from "@ngx-translate/core";
import {UserConfirmationService} from "../../core/services/user-confirmation.service";
import {EventPlayersComponent} from "../event-players/event-players.component";
import {formatLocalIsoDate, parseLocalDate} from "../../core/utils/chess-date.util";

export const eventDateRangeValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const from = control.get('dateFrom')?.value as Date | null;
  const to = control.get('dateTo')?.value as Date | null;
  if (!from || !to) {
    return null;
  }
  const fromMidnight = new Date(from.getFullYear(), from.getMonth(), from.getDate(), 0, 0, 0, 0).getTime();
  const toMidnight = new Date(to.getFullYear(), to.getMonth(), to.getDate(), 0, 0, 0, 0).getTime();
  return toMidnight < fromMidnight ? { dateRangeInvalid: true } : null;
};

@Component({
  selector: 'app-chess-update-event',
  imports: [
    Fieldset,
    SelectChessEventComponent,
    ReactiveFormsModule,
    FloatLabel,
    DatePicker,
    MultiSelect,
    Button,
    InputText,
    Textarea,
    Select,
    TranslatePipe,
    EventPlayersComponent
  ],
  templateUrl: './chess-update-event.component.html',
  styleUrl: './chess-update-event.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessUpdateEventComponent {
  private readonly chessService = inject(ChessService);
  private readonly confirmationService = inject(UserConfirmationService);

  events = rxResource({
    stream: () => this.chessService.events(),
    defaultValue: []
  });
  selectedEvent = signal<ChessEvent | undefined>(undefined);
  preselectedParticipants = rxResource({
    params: () => ({eventId: this.selectedEvent()?.id}),
    stream: (params) => {
      const eventId = params.params.eventId;
      if (eventId == undefined) {
        return of([]);
      }
      return this.chessService.eventParticipants(eventId);
    },
    defaultValue: []
  });

  categories = rxResource({
    stream: () => this.chessService.eventCategories(),
    defaultValue: []
  });

  organizers = rxResource({
    stream: () => this.chessService.eventOrganizers(),
    defaultValue: []
  });

  allPersons = rxResource({
    stream: () => this.chessService.persons(),
    defaultValue: []
  });
  selectedParticipants = signal<Person[]>([]);

  readonly eventModes = Object.values(EventMode);
  readonly platforms = Object.values(ChessPlatform);
  readonly timeControlCategories = Object.values(TimeControlCategory);
  readonly variants = Object.values(GameVariant);

  formGroup = new FormGroup({
    id: new FormControl<string>({ value: '', disabled: true }, { nonNullable: true }),
    title: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(255)]
    }),
    location: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.maxLength(255)]
    }),
    dateFrom: new FormControl<Date | null>(null, [Validators.required]),
    dateTo: new FormControl<Date | null>(null, [Validators.required]),
    eventMode: new FormControl<EventMode>(EventMode.OTB, {
      nonNullable: true,
      validators: [Validators.required]
    }),
    organizer: new FormControl<ChessEventOrganizer | null>(null),
    platforms: new FormControl<ChessPlatform[]>([], { nonNullable: true }),
    timeControlCategories: new FormControl<TimeControlCategory[]>([], { nonNullable: true }),
    variants: new FormControl<GameVariant[]>([GameVariant.STANDARD], { nonNullable: true }),
    categories: new FormControl<ChessEventCategory[]>([], { nonNullable: true }),
    url: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.maxLength(255), Validators.pattern(/^$|^https?:\/\/.+$/)]
    }),
    embedUrl: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.maxLength(255), Validators.pattern(/^$|^https?:\/\/.+$/)]
    }),
    internalComment: new FormControl<string>('', { nonNullable: true }),
  }, { validators: [eventDateRangeValidator] });

  constructor() {
    effect(() => {
      const selectedEvent = this.selectedEvent();
      this.patchForm(selectedEvent);
    });
    effect(() => {
      if (this.preselectedParticipants.isLoading()) {
        return;
      }
      const preselectedParticipants = this.preselectedParticipants.value();
      this.selectedParticipants.set([...preselectedParticipants]);
    });
  }

  patchForm(selectedEvent: ChessEvent | undefined) {
    if (selectedEvent == undefined) {
      this.resetFormAndParticipants();
      return;
    }

    this.selectedParticipants.set([]);

    const dateFrom = parseLocalDate(selectedEvent.dateFrom);
    const dateTo = parseLocalDate(selectedEvent.dateTo);

    this.formGroup.patchValue({
      id: selectedEvent.id ?? '',
      title: selectedEvent.title ?? '',
      location: selectedEvent.location ?? '',
      dateFrom,
      dateTo,
      eventMode: selectedEvent.eventMode ?? EventMode.OTB,
      organizer: selectedEvent.organizer ?? null,
      platforms: selectedEvent.platforms ?? [],
      timeControlCategories: selectedEvent.timeControlCategories ?? [],
      variants: selectedEvent.variants?.length ? selectedEvent.variants : [GameVariant.STANDARD],
      categories: selectedEvent.categories ?? [],
      url: selectedEvent.url ?? '',
      embedUrl: selectedEvent.embedUrl ?? '',
      internalComment: selectedEvent.internalComment ?? '',
    });
  }

  save() {
    if (this.formGroup.invalid) {
      return;
    }

    const raw = this.formGroup.getRawValue();
    const dateFrom = formatLocalIsoDate(raw.dateFrom);
    const dateTo = formatLocalIsoDate(raw.dateTo);
    if (!dateFrom || !dateTo) {
      return;
    }

    const event: WriteChessEvent = {
      title: raw.title.trim(),
      location: raw.location.trim() || null,
      dateFrom,
      dateTo,
      url: raw.url.trim() || null,
      embedUrl: raw.embedUrl.trim() || null,
      internalComment: raw.internalComment,
      eventMode: raw.eventMode,
      organizerId: raw.organizer?.id ?? null,
      platforms: raw.platforms,
      timeControlCategories: raw.timeControlCategories,
      variants: raw.variants,
      categoryIds: raw.categories.map(value => value.id),
      participantsIds: [...new Set(this.selectedParticipants().map(value => value.id))]
    };

    this.chessService.saveEvent(raw.id, event).subscribe(() => {
      this.clear();
      this.events.reload();
    });
  }

  clear() {
    this.selectedEvent.set(undefined);
    this.resetFormAndParticipants();
  }

  private resetFormAndParticipants() {
    this.formGroup.reset({
      id: '',
      title: '',
      location: '',
      dateFrom: null,
      dateTo: null,
      eventMode: EventMode.OTB,
      organizer: null,
      platforms: [],
      timeControlCategories: [],
      variants: [GameVariant.STANDARD],
      categories: [],
      url: '',
      embedUrl: '',
      internalComment: '',
    });
    this.selectedParticipants.set([]);
  }

  delete() {
    this.confirmationService.deleteConfirm({
      message: 'Are you sure you want to delete this event?',
      header: 'Delete Confirmation',
      accept: () => {
        const id = this.selectedEvent()?.id;
        if (id) {
          this.chessService.deleteEvent(id).subscribe(() => {
            this.clear();
            this.events.reload();
          });
        }
      }
    });
  }
}
