import {Component, input, output, signal} from '@angular/core';
import {Person} from "../../core/models/chess/chess.models";
import {InputTextModule} from "primeng/inputtext";
import {PaginatorModule} from "primeng/paginator";
import {TableModule} from "primeng/table";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {GenderIconPipe} from "../../core/pipes/gender-icon.pipe";
import {TranslatePipe} from "@ngx-translate/core";

export type SelectionMode = 'single' | 'multiple';

@Component({
  selector: 'app-select-chess-person',
  imports: [
    InputTextModule,
    PaginatorModule,
    TableModule,
    FaIconComponent,
    GenderIconPipe,
    TranslatePipe
],
  templateUrl: './select-chess-person.component.html',
  styleUrl: './select-chess-person.component.css'
})
export class SelectChessPersonComponent {

  readonly selectionMode = input<SelectionMode>('single');
  readonly persons = input<Person[]>([]);

  selectedPersons = signal<Person[] | Person | undefined>([]);
  readonly selectedPersonsEmitter = output<Person[] | Person | undefined>();


  onSelectionChange() {
    // TODO solution if input single, multiple. Doesnt work yet because table is always a step behind
    //  if(this.selectedPersons().length > 1) {
    //    const lastAdded = this.selectedPersons().pop()
    //    if(lastAdded){
    //      this.selectedPersons.set([lastAdded])
    //    }
    //  }
    this.selectedPersonsEmitter.emit(this.selectedPersons())
  }

}


