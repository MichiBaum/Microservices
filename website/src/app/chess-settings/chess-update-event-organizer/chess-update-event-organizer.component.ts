import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {FormControl, FormGroup, FormsModule, ReactiveFormsModule, Validators} from '@angular/forms';
import {rxResource} from '@angular/core/rxjs-interop';
import {FieldsetModule} from 'primeng/fieldset';
import {TableModule} from 'primeng/table';
import {InputTextModule} from 'primeng/inputtext';
import {Button} from 'primeng/button';
import {FloatLabel} from 'primeng/floatlabel';
import {IconField} from 'primeng/iconfield';
import {InputIcon} from 'primeng/inputicon';
import {TranslatePipe} from '@ngx-translate/core';
import {ChessService} from '../../core/api-services/chess.service';
import {ChessEventOrganizer, WriteChessEventOrganizer} from '../../core/models/chess/chess.models';
import {UserConfirmationService} from '../../core/services/user-confirmation.service';

@Component({
  selector: 'app-chess-update-event-organizer',
  imports: [
    FieldsetModule,
    TableModule,
    FormsModule,
    ReactiveFormsModule,
    InputTextModule,
    Button,
    FloatLabel,
    IconField,
    InputIcon,
    TranslatePipe,
  ],
  templateUrl: './chess-update-event-organizer.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChessUpdateEventOrganizerComponent {
  private readonly chessService = inject(ChessService);
  private readonly confirmationService = inject(UserConfirmationService);

  readonly organizers = rxResource({
    stream: () => this.chessService.eventOrganizers(),
    defaultValue: [],
  });

  readonly selectedOrganizer = signal<ChessEventOrganizer | undefined>(undefined);
  tableSearch = '';

  readonly formGroup = new FormGroup({
    id: new FormControl<string>({value: '', disabled: true}, {nonNullable: true}),
    name: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(255)],
    }),
    url: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.maxLength(255), Validators.pattern(/^$|^https?:\/\/.+$/)],
    }),
  });

  onSelectionChange(organizer: ChessEventOrganizer | undefined) {
    this.selectedOrganizer.set(organizer);
    this.formGroup.patchValue({
      id: organizer?.id ?? '',
      name: organizer?.name ?? '',
      url: organizer?.url ?? '',
    });
  }

  save() {
    if (this.formGroup.invalid) {
      return;
    }
    const raw = this.formGroup.getRawValue();
    const dto: WriteChessEventOrganizer = {
      name: raw.name.trim(),
      url: raw.url.trim() || null,
    };
    this.chessService.saveOrganizer(raw.id, dto).subscribe(() => {
      this.clear();
      this.organizers.reload();
    });
  }

  clear() {
    this.formGroup.reset({id: '', name: '', url: ''});
    this.selectedOrganizer.set(undefined);
  }

  confirmDelete() {
    const id = this.selectedOrganizer()?.id;
    if (!id) {
      return;
    }
    this.confirmationService.deleteConfirm({
      message: 'Are you sure you want to delete this organizer? Linked events will keep their data without an organizer.',
      header: 'Delete Confirmation',
      accept: () => {
        this.chessService.deleteOrganizer(id).subscribe(() => {
          this.clear();
          this.organizers.reload();
        });
      },
    });
  }
}
