import {Router} from '@angular/router';
import {inject, Injectable} from '@angular/core';
import {EnvironmentConfig} from "../config/environment.config";

@Injectable({
    providedIn: 'root'
})
export class RouterNavigationService {
    private router = inject(Router);
    private environment = inject(EnvironmentConfig)


    home() {
        this.router.navigate(['/home']);
    }

    github() {
        open('https://github.com/MichiBaum');
    }

    imprint() {
        this.router.navigate(['/imprint']);
    }

    chess() {
        this.router.navigate(['/chess']);
    }

    open(url: string) {
        window.open(url, '_blank');
    }

    openPopup(url: string) {
        const handle = window.open(url, '_blank', 'popup');
        if (!handle) {
            this.open(url)
        }
    }

    microservices() {
        this.router.navigate(['/microservices'])
    }

  dns() {
    this.router.navigate(['/dns'])
  }

    jaegerUrl(): string {
        return this.environment.jaeger();
    }

    jaeger() {
        open(this.jaegerUrl())
    }

    adminUrl(): string {
        return this.environment.adminService();
    }

    admin() {
        open(this.adminUrl())
    }

    grafanaUrl(): string {
        return this.environment.grafana();
    }

    grafana() {
        open(this.grafanaUrl())
    }

    prometheusUrl(): string {
        return this.environment.prometheus();
    }

    prometheus() {
        open(this.prometheusUrl())
    }

    login() {
        this.router.navigate(['/login']);
    }

    about_me() {
        this.router.navigate(['/about-me']);
    }

    donate() {
        this.router.navigate(['/donate']);
    }

    buymeacoffee() {
        open('https://www.buymeacoffee.com/michibaum');
    }

    linkedIn() {
        open('https://linkedin.com/in/michael-baumberger-a06306198/')
    }

    hosttech() {
        open('https://www.hosttech.ch/?promocode=31886957')
    }

    register() {
        this.router.navigate(['/register']);
    }

    fitness() {
        this.router.navigate(['/fitness']);
    }

    music() {
        this.router.navigate(['/music']);
    }

    vpn() {
        this.router.navigate(['/vpn']);
    }

    settings() {
        this.router.navigate(['/settings']);
    }

    settings_security() {
        this.router.navigate(['/settings/security']);
    }

    donateGithub() {
        open('https://github.com/sponsors/MichiBaum')
    }
}
