import {Pipe, PipeTransform} from "@angular/core";
import {IconDefinition} from "@fortawesome/angular-fontawesome";
import {faCalendarDay, faCalendarPlus, faCalendarXmark} from "@fortawesome/free-solid-svg-icons";
import {faClock} from "@fortawesome/free-regular-svg-icons";
import {ChessEventSummary} from "../models/chess/chess.models";
import {parseLocalDate} from "../utils/chess-date.util";

@Pipe({
  name: 'eventIcon',
})
export class EventIconPipe implements PipeTransform {

  transform(event: ChessEventSummary): IconDefinition {
    const dateFrom = parseLocalDate(event.dateFrom);
    const dateTo = parseLocalDate(event.dateTo);
    if (dateFrom && dateTo) {
      const now = new Date();
      const current = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0, 0).getTime();
      const fromTime = dateFrom.getTime();
      const toTime = dateTo.getTime();
      if (toTime >= current && fromTime <= current) {
        return faCalendarDay;
      }
      if (toTime < current) {
        return faCalendarXmark;
      }
      if (fromTime > current) {
        return faCalendarPlus;
      }
    }
    return faClock;
  }
}
