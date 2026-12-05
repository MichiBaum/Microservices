import {Component, inject, OnDestroy, OnInit, signal} from '@angular/core';
import {MenuItem} from "primeng/api";
import {TranslateModule} from "@ngx-translate/core";
import {RouterNavigationService} from "../../core/services/router-navigation.service";
import {Button} from "primeng/button";
import {MenuModule} from "primeng/menu";
import {LightDarkModeService} from "../../core/services/light-dark-mode.service";
import {
    faBars, faChartLine,
    faChess,
    faCoffee,
    faCompactDisc,
    faDumbbell,
    faGear,
    faHouse,
    faKey,
    faLightbulb,
    faMap,
    faMicrochip,
    faShieldHalved,
    faStamp,
    faUser
} from "@fortawesome/free-solid-svg-icons";
import {FaIconComponent} from "@fortawesome/angular-fontawesome";
import {faGithub} from "@fortawesome/free-brands-svg-icons";
import {Sides} from "../../core/config/sides";
import {PermissionService} from "../../core/services/permission.service";
import {AuthService} from "../../core/api-services/auth.service";
import {ImageModule} from "primeng/image";
import {Permissions} from "../../core/config/permissions";
import {LanguageSelectComponent} from "../../language-select/language-select.component";
import {Drawer, DrawerModule} from "primeng/drawer";

import {Subscription} from "rxjs";
import {NgOptimizedImage} from "@angular/common";

@Component({
    selector: 'app-navigation',
  imports: [
    MenuModule,
    FaIconComponent,
    ImageModule,
    TranslateModule,
    LanguageSelectComponent,
    Drawer,
    DrawerModule,
    Button,
    NgOptimizedImage,
  ],
    templateUrl: './navigation.component.html',
    styleUrl: './navigation.component.css',
})
export class NavigationComponent implements OnInit, OnDestroy {
    navItems = signal<MenuItem[]>([]);
    sidebarVisible = signal(false);
    menuStyle = {
        border: {
            color: "var(--p-drawer-background)"
        }
    }
    protected readonly buttonIcon = faBars;
    private readonly routerNavigationService = inject(RouterNavigationService);
    private readonly lightDarkModeService = inject(LightDarkModeService);
    private readonly permissionService = inject(PermissionService);
    private readonly authService = inject(AuthService);

    ngOnInit(): void {
        this.navItems.set(this.getNavItems())
    }

    ngOnDestroy(): void {
        this.successLoginSubscription.unsubscribe();
        this.logoutSubscription.unsubscribe();
    }

    getNavItems = () =>
        [
            {
                label: 'navigation.apps',
                items: [
                    {
                        label: Sides.login.translationKey,
                        customIcon: faKey,
                        visible: !this.permissionService.isAuthenticated(),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.login();
                        }
                    } as MenuItem,
                    {
                        label: Sides.home.translationKey,
                        customIcon: faHouse,
                        visible: true,
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.home();
                        }
                    } as MenuItem,
                    {
                        label: Sides.fitness.translationKey,
                        customIcon: faDumbbell,
                        visible: this.permissionService.hasAnyOf([Permissions.FITNESS_SERVICE]),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.fitness();
                        }
                    } as MenuItem,
                    {
                        label: Sides.music.translationKey,
                        customIcon: faCompactDisc,
                        visible: Sides.music.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.music();
                        }
                    } as MenuItem,
                    {
                        label: Sides.chess.translationKey,
                        customIcon: faChess,
                        visible: true,
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.chess();
                        },
                    } as MenuItem,
                    {
                        label: Sides.vpn.translationKey,
                        customIcon: faShieldHalved,
                        visible: Sides.vpn.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.vpn();
                        }
                    } as MenuItem,
                    {
                        label: Sides.settings.translationKey,
                        customIcon: faGear,
                        visible: this.permissionService.isAuthenticated(),
                        command: () => {
                            this.sidebarVisible.set(false);
                            this.routerNavigationService.settings();
                        }
                    } as MenuItem
                ]
            },
            {
                label: 'navigation.developer-and-project',
                items: [
                    {
                        label: Sides.about_me.translationKey,
                        customIcon: faUser,
                        visible: Sides.about_me.canActivate(this.permissionService), // TODO
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.about_me();
                        }
                    },
                    {
                        label: Sides.donate.translationKey,
                        customIcon: faCoffee,
                        visible: Sides.donate.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.donate();
                        }
                    } as MenuItem,
                    {
                        label: 'navigation.github',
                        customIcon: faGithub,
                        visible: true,
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.github();
                        }
                    } as MenuItem
                ]
            },
            {
                label: 'navigation.admin',
                items: [
                    {
                        label: Sides.microservices.translationKey,
                        customIcon: faMicrochip,
                        visible: Sides.microservices.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false);
                            this.authService.setJwtAsCookie();
                            this.routerNavigationService.microservices();
                        }
                    } as MenuItem,
                  {
                    label: Sides.dns.translationKey,
                    customIcon: faMicrochip,
                    visible: Sides.dns.canActivate(this.permissionService),
                    command: () => {
                      this.sidebarVisible.set(false);
                      this.routerNavigationService.dns();
                    }
                  } as MenuItem,
                    {
                        label: 'navigation.admin-service',
                        customIcon: faMicrochip,
                        visible: Sides.microservices.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false);
                            this.authService.setJwtAsCookie();
                            this.routerNavigationService.admin();
                        },
                    } as MenuItem,
                    {
                        label: 'navigation.jaeger',
                        customIcon: faMap,
                        visible: Sides.microservices.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.authService.setJwtAsCookie();
                            this.routerNavigationService.jaeger();
                        },
                    } as MenuItem,
                    {
                        label: 'navigation.grafana',
                        customIcon: faChartLine,
                        visible: Sides.microservices.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.authService.setJwtAsCookie();
                            this.routerNavigationService.grafana();
                        },
                    } as MenuItem,
                    {
                        label: 'navigation.prometheus',
                        customIcon: faMap,
                        visible: Sides.microservices.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.authService.setJwtAsCookie();
                            this.routerNavigationService.prometheus();
                        },
                    } as MenuItem,
                ]
            },
            {
                label: 'navigation.else',
                items: [
                    {
                        label: 'navigation.light-dark-mode',
                        customIcon: faLightbulb,
                        visible: true,
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.lightDarkModeService.changeMode(document);
                        }
                    } as MenuItem,
                    {
                        label: Sides.imprint.translationKey,
                        customIcon: faStamp,
                        visible: Sides.imprint.canActivate(this.permissionService),
                        command: () => {
                            this.sidebarVisible.set(false)
                            this.routerNavigationService.imprint();
                        }
                    } as MenuItem,
                ]
            }
        ] as MenuItem[];

    private successLoginSubscription: Subscription = this.authService.successLoginEmitter.subscribe(() => {
        this.navItems.set(this.getNavItems())
    });
    private logoutSubscription: Subscription = this.authService.logoutEmitter.subscribe(() => {
        this.navItems.set(this.getNavItems())
    });

    anyItemsVisible(items: MenuItem[]): boolean {
        return items.some(item => item.visible);
    }
}


