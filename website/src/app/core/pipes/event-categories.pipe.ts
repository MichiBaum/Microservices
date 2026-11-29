import {Pipe, PipeTransform} from '@angular/core';
import {ChessEventCategory} from '../models/chess/chess.models';

@Pipe({
  name: 'eventCategories',
})
export class EventCategoriesPipe implements PipeTransform {
  transform(categories: ChessEventCategory[] | undefined | null): string {
    if (!categories || categories.length === 0) {
      return '';
    }
    return categories.map(category => category.title).join(', ');
  }
}
