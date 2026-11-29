import {Component, input} from '@angular/core';
import {Card} from "primeng/card";
import {FormsModule} from "@angular/forms";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {IconDefinition} from "@fortawesome/free-solid-svg-icons";

@Component({
  selector: 'app-about-me-experience-card',
  imports: [
    Card,
    FormsModule,
    FaIconComponent,
  ],
  templateUrl: './about-me-experience-card.component.html',
  styleUrl: './about-me-experience-card.component.css',
})
export class AboutMeExperienceCardComponent {

  title = input.required<string>();
  subtitle = input<string>();
  description = input<string>();
  icon = input<IconDefinition>();

}
