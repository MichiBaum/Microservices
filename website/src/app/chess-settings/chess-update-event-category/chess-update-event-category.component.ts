import {ChangeDetectionStrategy, Component, inject, signal} from '@angular/core';
import {ChessService} from "../../core/api-services/chess.service";
import {FieldsetModule} from "primeng/fieldset";
import {SelectChessEventCategoryComponent} from "../select-chess-event-category/select-chess-event-category.component";
import {ChessEventCategory, WriteChessEventCategory} from "../../core/models/chess/chess.models";
import {FormControl, FormGroup, FormsModule, ReactiveFormsModule, Validators} from "@angular/forms";
import {InputGroupAddonModule} from "primeng/inputgroupaddon";
import {InputGroupModule} from "primeng/inputgroup";
import {InputTextModule} from "primeng/inputtext";
import {Button} from "primeng/button";
import {FloatLabel} from "primeng/floatlabel";
import {rxResource} from "@angular/core/rxjs-interop";
import {UserConfirmationService} from "../../core/services/user-confirmation.service";

@Component({
  selector: 'app-chess-update-event-category',
  imports: [
    FieldsetModule,
    SelectChessEventCategoryComponent,
    FormsModule,
    InputGroupAddonModule,
    InputGroupModule,
    InputTextModule,
    ReactiveFormsModule,
    Button,
    FloatLabel
  ],
  templateUrl: './chess-update-event-category.component.html',
  styleUrl: './chess-update-event-category.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush
})
export class ChessUpdateEventCategoryComponent {
  private readonly chessService = inject(ChessService);
  private readonly confirmationService = inject(UserConfirmationService);

  categories = rxResource({
    stream: () => this.chessService.eventCategories(),
    defaultValue: []
  })
  selectedCategory = signal<ChessEventCategory | undefined>(undefined)

  formGroup: FormGroup = new FormGroup({
    id: new FormControl<string | null>({
      value: '',
      disabled: true
    }),
    title: new FormControl<string>({
      value: '',
      disabled: false
    }, [
      Validators.required,
      Validators.maxLength(255)
    ]),
    description: new FormControl<string>({
      value: '',
      disabled: false
    }, [
      Validators.required,
      Validators.maxLength(255)
    ]),
  })

  onCategorySelect(category: ChessEventCategory | undefined) {
    this.selectedCategory.set(category);
    this.patchForm(category)
  }

  private patchForm(selectedCategory: ChessEventCategory | undefined) {
    this.formGroup?.patchValue({
      id: selectedCategory?.id ?? '',
      title: selectedCategory?.title ?? '',
      description: selectedCategory?.description ?? '',
    })
  }

  save() {
    if (this.formGroup.invalid) {
      return;
    }

    const category: WriteChessEventCategory = {
      title: this.formGroup.controls['title'].value,
      description: this.formGroup.controls['description'].value
    }

    const id = this.formGroup.controls['id'].value ?? ""
    this.chessService.saveCategory(id, category).subscribe(() => {
      this.clear()
      this.categories.reload()
    })
  }

  clear() {
    this.formGroup.reset();
    this.selectedCategory.set(undefined);
  }

  confirmDelete() {
    const id = this.selectedCategory()?.id;
    if (!id) {
      return;
    }
    this.confirmationService.deleteConfirm({
      message: 'Are you sure you want to delete this category? Events will remain intact without this category.',
      header: 'Delete Confirmation',
      accept: () => {
        this.chessService.deleteCategory(id).subscribe(() => {
          this.clear();
          this.categories.reload();
        });
      }
    });
  }
}
