import { describe, it, expect, beforeEach, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { provideTranslateService, TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { DnsComponent } from './dns.component';
import { HosttechService } from '../core/api-services/hosttech.service';
import { UserInfoService } from '../core/services/user-info.service';
import { CustomConfirmation, UserConfirmationService } from '../core/services/user-confirmation.service';
import { ZoneDto } from '../core/models/dns/dns.model';

describe('DnsComponent', () => {
  let component: DnsComponent;
  let fixture: ComponentFixture<DnsComponent>;

  let hosttechServiceMock: {
    getTokenStatus: ReturnType<typeof vi.fn>;
    saveToken: ReturnType<typeof vi.fn>;
    removeToken: ReturnType<typeof vi.fn>;
    getZones: ReturnType<typeof vi.fn>;
    removeAcmeChallengeRecords: ReturnType<typeof vi.fn>;
  };
  let userInfoServiceMock: {
    info: ReturnType<typeof vi.fn>;
    success: ReturnType<typeof vi.fn>;
    warn: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
  };
  let userConfirmationServiceMock: {
    deleteConfirm: ReturnType<typeof vi.fn>;
  };

  const sampleZones: ZoneDto[] = [
    {
      id: 10,
      name: 'michibaum.ch',
      email: 'admin@michibaum.ch',
      ttl: 3600,
      nameserver: 'ns1.hosttech.eu',
      dnssec: true,
      dnssecEmail: null
    }
  ];

  beforeEach(async () => {
    hosttechServiceMock = {
      getTokenStatus: vi.fn().mockReturnValue(of({ configured: false })),
      saveToken: vi.fn().mockReturnValue(of(undefined)),
      removeToken: vi.fn().mockReturnValue(of(undefined)),
      getZones: vi.fn().mockReturnValue(of(sampleZones)),
      removeAcmeChallengeRecords: vi.fn().mockReturnValue(
        of({ scannedZones: 1, deletedRecords: 2, failedZones: [] })
      )
    };
    userInfoServiceMock = {
      info: vi.fn(),
      success: vi.fn(),
      warn: vi.fn(),
      error: vi.fn()
    };
    userConfirmationServiceMock = {
      deleteConfirm: vi.fn()
    };

    await TestBed.configureTestingModule({
      imports: [DnsComponent],
      providers: [
        provideAnimationsAsync(),
        provideTranslateService({ fallbackLang: 'en' }),
        { provide: HosttechService, useValue: hosttechServiceMock },
        { provide: UserInfoService, useValue: userInfoServiceMock },
        { provide: UserConfirmationService, useValue: userConfirmationServiceMock }
      ]
    }).compileComponents();

    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', {
      dns: {
        title: 'Hosttech DNS Management',
        token: {
          'setup-title': 'Connect Your Hosttech API Token',
          'error-summary': 'Hosttech Token Error',
          'error-invalid': 'Hosttech rejected the provided API token.',
          'error-revoked': 'Token revoked.',
          'save-success-summary': 'Hosttech Connected',
          'save-success-detail': 'Verified.',
          'remove-success-summary': 'Token Cleared',
          'remove-success-detail': 'Cleared.',
          'session-expired-summary': 'Hosttech Token Required',
          'session-expired-detail': 'Expired.'
        },
        acme: {
          'success-summary': 'ACME Records Removed',
          'success-detail': 'Removed {{deletedRecords}} record(s) across {{scannedZones}} zone(s).',
          'partial-summary': 'ACME Cleanup Partially Completed',
          'partial-detail': 'Removed {{deletedRecords}} across {{scannedZones}} zone(s). Failed: {{failedZones}}.'
        }
      }
    });
    translate.use('en');
  });

  async function createComponent(): Promise<void> {
    fixture = TestBed.createComponent(DnsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('shows token setup form when token is not configured in memory', async () => {
    await createComponent();

    expect(component.tokenConfigured()).toBe(false);
    expect(hosttechServiceMock.getZones).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Connect Your Hosttech API Token');
  });

  it('loads and displays DNS zones immediately when token is already configured', async () => {
    hosttechServiceMock.getTokenStatus.mockReturnValue(of({ configured: true }));

    await createComponent();

    expect(component.tokenConfigured()).toBe(true);
    expect(hosttechServiceMock.getZones).toHaveBeenCalledTimes(1);
    expect(component.zones()).toEqual(sampleZones);
    expect(fixture.nativeElement.textContent).toContain('michibaum.ch');
  });

  it('verifies and saves token, transitions to connected view, and loads zones', async () => {
    await createComponent();

    component.tokenControl.setValue('  ht_valid_token  ');
    component.onSubmitToken();

    expect(hosttechServiceMock.saveToken).toHaveBeenCalledWith('ht_valid_token');
    expect(component.tokenConfigured()).toBe(true);
    expect(component.tokenControl.value).toBe('');
    expect(hosttechServiceMock.getZones).toHaveBeenCalledTimes(1);
    expect(userInfoServiceMock.success).toHaveBeenCalledWith('Hosttech Connected', 'Verified.');
  });

  it('shows invalid token error and stays on setup form when Hosttech rejects token with 400', async () => {
    hosttechServiceMock.saveToken.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 400, error: { code: 'INVALID_HOSTTECH_TOKEN' } }))
    );

    await createComponent();
    component.tokenControl.setValue('invalid-token');
    component.onSubmitToken();

    expect(component.tokenConfigured()).toBe(false);
    expect(userInfoServiceMock.error).toHaveBeenCalledWith(
      'Hosttech Token Error',
      'Hosttech rejected the provided API token.'
    );
  });

  it('confirms and removes ACME challenge records showing summary counts then refreshes zones', async () => {
    hosttechServiceMock.getTokenStatus.mockReturnValue(of({ configured: true }));
    userConfirmationServiceMock.deleteConfirm.mockImplementation((cfg: CustomConfirmation) => {
      cfg.accept?.();
    });

    await createComponent();
    component.confirmRemoveAcmeRecords();

    expect(hosttechServiceMock.removeAcmeChallengeRecords).toHaveBeenCalledTimes(1);
    expect(hosttechServiceMock.getZones).toHaveBeenCalledTimes(2);
    expect(userInfoServiceMock.success).toHaveBeenCalledWith(
      'ACME Records Removed',
      'Removed 2 record(s) across 1 zone(s).'
    );
  });

  it('shows warning toast when ACME cleanup partially fails on one or more zones', async () => {
    hosttechServiceMock.getTokenStatus.mockReturnValue(of({ configured: true }));
    hosttechServiceMock.removeAcmeChallengeRecords.mockReturnValue(
      of({ scannedZones: 3, deletedRecords: 2, failedZones: ['rate-limited.ch'] })
    );

    await createComponent();
    component.removeAcmeRecords();

    expect(userInfoServiceMock.warn).toHaveBeenCalledWith(
      'ACME Cleanup Partially Completed',
      'Removed 2 across 3 zone(s). Failed: rate-limited.ch.'
    );
    expect(userInfoServiceMock.success).not.toHaveBeenCalled();
  });

  it('returns to token setup state when server responds 428 Precondition Required (expired in-memory token)', async () => {
    hosttechServiceMock.getTokenStatus.mockReturnValue(of({ configured: true }));
    await createComponent();

    hosttechServiceMock.getZones.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 428, error: { code: 'HOSTTECH_TOKEN_REQUIRED' } }))
    );
    component.loadZones();

    expect(component.tokenConfigured()).toBe(false);
    expect(component.zones()).toEqual([]);
    expect(userInfoServiceMock.info).toHaveBeenCalledWith('Hosttech Token Required', 'Expired.');
  });

  it('clears token from memory on confirmation and resets zones', async () => {
    hosttechServiceMock.getTokenStatus.mockReturnValue(of({ configured: true }));
    userConfirmationServiceMock.deleteConfirm.mockImplementation((cfg: CustomConfirmation) => {
      cfg.accept?.();
    });

    await createComponent();
    component.confirmRemoveToken();

    expect(hosttechServiceMock.removeToken).toHaveBeenCalledTimes(1);
    expect(component.tokenConfigured()).toBe(false);
    expect(component.zones()).toEqual([]);
    expect(userInfoServiceMock.info).toHaveBeenCalledWith('Token Cleared', 'Cleared.');
  });
});
