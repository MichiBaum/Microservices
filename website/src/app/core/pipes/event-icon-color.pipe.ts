import {Pipe, PipeTransform} from "@angular/core";
import {ChessEventSummary} from "../models/chess/chess.models";
import {parseLocalDate} from "../utils/chess-date.util";

@Pipe({
  name: 'eventIconColor',
})
export class EventIconColorPipe implements PipeTransform {

  transform(event: ChessEventSummary): string {
    const dateFrom = parseLocalDate(event.dateFrom);
    const dateTo = parseLocalDate(event.dateTo);
    if (dateFrom && dateTo) {
      const now = new Date();
      const current = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0, 0).getTime();
      const fromTime = dateFrom.getTime();
      const toTime = dateTo.getTime();
      if (toTime >= current && fromTime <= current) {
        return "color: #15803d";
      }
      if (toTime < current) {
        return "color: #b91c1c";
      }
      if (fromTime > current) {
        return "color: #0369a1";
      }
    }
    return "";
  }
}
