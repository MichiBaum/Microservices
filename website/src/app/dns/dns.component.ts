import { ChangeDetectionStrategy, Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Button } from 'primeng/button';
import { CardModule } from 'primeng/card';
import { FloatLabelModule } from 'primeng/floatlabel';
import { PasswordModule } from 'primeng/password';
import { Tag } from 'primeng/tag';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import {
  faBroom,
  faGlobe,
  faKey,
  faLock,
  faRotate,
  faTrash
} from '@fortawesome/free-solid-svg-icons';
import { HosttechService } from '../core/api-services/hosttech.service';
import { ZoneDto } from '../core/models/dns/dns.model';
import { UserInfoService } from '../core/services/user-info.service';
import { UserConfirmationService } from '../core/services/user-confirmation.service';

@Component({
  selector: 'app-dns',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    Button,
    CardModule,
    FloatLabelModule,
    PasswordModule,
    Tag,
    FaIconComponent
  ],
  templateUrl: './dns.component.html',
  styleUrl: './dns.component.css',
})
export class DnsComponent implements OnInit {
  private readonly hosttechService = inject(HosttechService);
  private readonly userInfoService = inject(UserInfoService);
  private readonly userConfirmationService = inject(UserConfirmationService);
  private readonly translate = inject(TranslateService);

  protected readonly faGlobe = faGlobe;
  protected readonly faKey = faKey;
  protected readonly faLock = faLock;
  protected readonly faRotate = faRotate;
  protected readonly faBroom = faBroom;
  protected readonly faTrash = faTrash;

  readonly initializing = signal<boolean>(true);
  readonly tokenConfigured = signal<boolean>(false);
  readonly savingToken = signal<boolean>(false);
  readonly loadingZones = signal<boolean>(false);
  readonly removingAcme = signal<boolean>(false);
  readonly removingToken = signal<boolean>(false);
  readonly zones = signal<ZoneDto[]>([]);

  readonly tokenForm = new FormGroup({
    token: new FormControl<string>('', {
      nonNullable: true,
      validators: [Validators.required]
    })
  });

  get tokenControl(): FormControl<string> {
    return this.tokenForm.controls.token;
  }

  ngOnInit(): void {
    this.checkTokenStatus();
  }

  checkTokenStatus(): void {
    this.initializing.set(true);
    this.hosttechService.getTokenStatus().subscribe({
      next: (status) => {
        this.initializing.set(false);
        this.tokenConfigured.set(status.configured);
        if (status.configured) {
          this.loadZones();
        }
      },
      error: () => {
        this.initializing.set(false);
        this.userInfoService.error(
          this.translate.instant('dns.token.error-summary'),
          this.translate.instant('dns.token.status-error-detail')
        );
      }
    });
  }

  onSubmitToken(): void {
    if (this.savingToken()) {
      return;
    }
    const rawValue = this.tokenControl.value.trim();
    if (!rawValue) {
      this.tokenControl.setValue('');
      this.tokenForm.markAllAsTouched();
      return;
    }

    this.savingToken.set(true);
    this.hosttechService.saveToken(rawValue).subscribe({
      next: () => {
        this.savingToken.set(false);
        this.tokenForm.reset();
        this.tokenConfigured.set(true);
        this.userInfoService.success(
          this.translate.instant('dns.token.save-success-summary'),
          this.translate.instant('dns.token.save-success-detail')
        );
        this.loadZones();
      },
      error: (err: unknown) => {
        this.savingToken.set(false);
        const detailKey = this.resolveSaveTokenErrorKey(err);
        this.userInfoService.error(
          this.translate.instant('dns.token.error-summary'),
          this.translate.instant(detailKey)
        );
      }
    });
  }

  loadZones(): void {
    this.loadingZones.set(true);
    this.hosttechService.getZones().subscribe({
      next: (zones) => {
        this.zones.set(zones);
        this.loadingZones.set(false);
      },
      error: (err: unknown) => {
        this.loadingZones.set(false);
        if (this.handleExpiredOrRevokedToken(err)) {
          return;
        }
        this.userInfoService.error(
          this.translate.instant('dns.zones.error-summary'),
          this.translate.instant('dns.zones.load-error-detail')
        );
      }
    });
  }

  confirmRemoveAcmeRecords(): void {
    this.userConfirmationService.deleteConfirm({
      header: this.translate.instant('dns.acme.confirm-title'),
      message: this.translate.instant('dns.acme.confirm-message'),
      closable: true,
      closeOnEscape: true,
      accept: () => {
        this.removeAcmeRecords();
      }
    });
  }

  removeAcmeRecords(): void {
    if (this.removingAcme()) {
      return;
    }
    this.removingAcme.set(true);
    this.hosttechService.removeAcmeChallengeRecords().subscribe({
      next: (result) => {
        this.removingAcme.set(false);
        if (result.failedZones.length > 0) {
          this.userInfoService.warn(
            this.translate.instant('dns.acme.partial-summary'),
            this.translate.instant('dns.acme.partial-detail', {
              deletedRecords: result.deletedRecords,
              scannedZones: result.scannedZones,
              failedZones: result.failedZones.join(', ')
            })
          );
        } else {
          this.userInfoService.success(
            this.translate.instant('dns.acme.success-summary'),
            this.translate.instant('dns.acme.success-detail', {
              deletedRecords: result.deletedRecords,
              scannedZones: result.scannedZones
            })
          );
        }
        this.loadZones();
      },
      error: (err: unknown) => {
        this.removingAcme.set(false);
        if (this.handleExpiredOrRevokedToken(err)) {
          return;
        }
        this.userInfoService.error(
          this.translate.instant('dns.acme.error-summary'),
          this.translate.instant('dns.acme.error-detail')
        );
      }
    });
  }

  confirmRemoveToken(): void {
    this.userConfirmationService.deleteConfirm({
      header: this.translate.instant('dns.token.remove-confirm-title'),
      message: this.translate.instant('dns.token.remove-confirm-message'),
      closable: true,
      closeOnEscape: true,
      accept: () => {
        this.removeToken();
      }
    });
  }

  removeToken(): void {
    if (this.removingToken()) {
      return;
    }
    this.removingToken.set(true);
    this.hosttechService.removeToken().subscribe({
      next: () => {
        this.removingToken.set(false);
        this.tokenConfigured.set(false);
        this.zones.set([]);
        this.tokenForm.reset();
        this.userInfoService.info(
          this.translate.instant('dns.token.remove-success-summary'),
          this.translate.instant('dns.token.remove-success-detail')
        );
      },
      error: () => {
        this.removingToken.set(false);
        this.userInfoService.error(
          this.translate.instant('dns.token.error-summary'),
          this.translate.instant('dns.token.remove-error-detail')
        );
      }
    });
  }

  private resolveSaveTokenErrorKey(err: unknown): string {
    if (err instanceof HttpErrorResponse) {
      if (err.status === 400) {
        return 'dns.token.error-invalid';
      }
      if (err.status === 502) {
        return 'dns.token.error-upstream';
      }
    }
    return 'dns.token.error-generic';
  }

  private handleExpiredOrRevokedToken(err: unknown): boolean {
    if (!(err instanceof HttpErrorResponse)) {
      return false;
    }
    if (err.status === 428) {
      this.tokenConfigured.set(false);
      this.zones.set([]);
      this.userInfoService.info(
        this.translate.instant('dns.token.session-expired-summary'),
        this.translate.instant('dns.token.session-expired-detail')
      );
      return true;
    }
    if (err.status === 400 && err.error?.code === 'INVALID_HOSTTECH_TOKEN') {
      this.tokenConfigured.set(false);
      this.zones.set([]);
      this.userInfoService.error(
        this.translate.instant('dns.token.error-summary'),
        this.translate.instant('dns.token.error-revoked')
      );
      return true;
    }
    return false;
  }
}
