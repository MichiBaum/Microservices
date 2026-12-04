import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { HosttechService } from './hosttech.service';
import { EnvironmentConfig } from '../config/environment.config';

describe('HosttechService', () => {
  let service: HosttechService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: EnvironmentConfig,
          useValue: {
            adminService: () => 'https://admin.michibaum.ch'
          }
        }
      ]
    });

    service = TestBed.inject(HosttechService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('requests token status via GET /api/hosttech/token/status without query params', () => {
    let configured: boolean | undefined;
    service.getTokenStatus().subscribe((res) => {
      configured = res.configured;
    });

    const req = httpMock.expectOne('https://admin.michibaum.ch/api/hosttech/token/status');
    expect(req.request.method).toBe('GET');
    req.flush({ configured: true });

    expect(configured).toBe(true);
  });

  it('saves token via PUT /api/hosttech/token in JSON body (never in URL)', () => {
    service.saveToken('secret-ht-token').subscribe();

    const req = httpMock.expectOne('https://admin.michibaum.ch/api/hosttech/token');
    expect(req.request.method).toBe('PUT');
    expect(req.request.urlWithParams).not.toContain('secret-ht-token');
    expect(req.request.body).toEqual({ token: 'secret-ht-token' });
    req.flush(null);
  });

  it('removes token via DELETE /api/hosttech/token', () => {
    service.removeToken().subscribe();

    const req = httpMock.expectOne('https://admin.michibaum.ch/api/hosttech/token');
    expect(req.request.method).toBe('DELETE');
    req.flush(null);
  });

  it('loads zones via GET /api/hosttech/zones and triggers ACME cleanup via POST', () => {
    service.getZones().subscribe((zones) => {
      expect(zones.length).toBe(1);
      expect(zones[0].name).toBe('michibaum.ch');
    });

    const zonesReq = httpMock.expectOne('https://admin.michibaum.ch/api/hosttech/zones');
    expect(zonesReq.request.method).toBe('GET');
    zonesReq.flush([
      {
        id: 1,
        name: 'michibaum.ch',
        email: 'admin@michibaum.ch',
        ttl: 3600,
        nameserver: 'ns1.hosttech.eu',
        dnssec: true,
        dnssecEmail: null
      }
    ]);

    let cleanupSummary: { scannedZones: number; deletedRecords: number; failedZones: string[] } | undefined;
    service.removeAcmeChallengeRecords().subscribe((res) => {
      cleanupSummary = res;
    });
    const acmeReq = httpMock.expectOne('https://admin.michibaum.ch/api/hosttech/remove-acme-challenge-records');
    expect(acmeReq.request.method).toBe('POST');
    acmeReq.flush({ scannedZones: 1, deletedRecords: 2, failedZones: [] });

    expect(cleanupSummary).toEqual({ scannedZones: 1, deletedRecords: 2, failedZones: [] });
  });
});
