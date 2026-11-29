import {Component, inject} from '@angular/core';
import {CardModule} from "primeng/card";
import {Button} from "primeng/button";
import {RouterNavigationService} from "../core/services/router-navigation.service";
import {TranslateModule} from "@ngx-translate/core";
import {NgOptimizedImage} from "@angular/common";
import {Skeleton} from "primeng/skeleton";
import {ScrollTopModule} from "primeng/scrolltop";
import {AboutMeExperienceComponent} from "./about-me-experience/about-me-experience.component";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faBookOpen, faBriefcase, faCode, faComments, faHeart, faUser} from "@fortawesome/free-solid-svg-icons";
import {faGithub, faLinkedin} from "@fortawesome/free-brands-svg-icons";

@Component({
  selector: 'app-about-me',
  imports: [
    CardModule,
    Button,
    TranslateModule,
    NgOptimizedImage,
    Skeleton,
    ScrollTopModule,
    AboutMeExperienceComponent,
    FaIconComponent
  ],
  templateUrl: './about-me.component.html',
  styleUrl: './about-me.component.css'
})
export class AboutMeComponent {
  private readonly routerNavigationService = inject(RouterNavigationService);

  protected readonly faUser = faUser;
  protected readonly faCode = faCode;
  protected readonly faBookOpen = faBookOpen;
  protected readonly faComments = faComments;
  protected readonly faBriefcase = faBriefcase;
  protected readonly faLinkedin = faLinkedin;
  protected readonly faGithub = faGithub;
  protected readonly faHeart = faHeart;

  /**
   * Navigates to the LinkedIn page using the router navigation service.
   *
   * @return {void} This method does not return a value.
   */
  openLinkedIn(): void {
    this.routerNavigationService.linkedIn()
  }

  /**
   * Navigates the user to the GitHub page using the router navigation service.
   *
   * @return {void}
   */
  openGithub(): void {
    this.routerNavigationService.github()
  }

  /**
   * Navigates the application to the donate page using the router navigation service.
   *
   * @return {void}
   */
  openDonate(): void {
    this.routerNavigationService.donate()
  }

}


