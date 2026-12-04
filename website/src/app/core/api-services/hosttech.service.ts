import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { EnvironmentConfig } from '../config/environment.config';
import {
  AcmeCleanupResultDto,
  HosttechTokenStatusDto,
  SaveHosttechTokenRequestDto,
  ZoneDto
} from '../models/dns/dns.model';

@Injectable({ providedIn: 'root' })
export class HosttechService {
  private readonly http = inject(HttpClient);
  private readonly environment = inject(EnvironmentConfig);

  private get baseUrl(): string {
    return `${this.environment.adminService()}/api/hosttech`;
  }

  getTokenStatus(): Observable<HosttechTokenStatusDto> {
    return this.http.get<HosttechTokenStatusDto>(`${this.baseUrl}/token/status`);
  }

  saveToken(token: string): Observable<void> {
    const payload: SaveHosttechTokenRequestDto = { token };
    return this.http.put<void>(`${this.baseUrl}/token`, payload);
  }

  removeToken(): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/token`);
  }

  getZones(): Observable<ZoneDto[]> {
    return this.http.get<ZoneDto[]>(`${this.baseUrl}/zones`);
  }

  removeAcmeChallengeRecords(): Observable<AcmeCleanupResultDto> {
    return this.http.post<AcmeCleanupResultDto>(`${this.baseUrl}/remove-acme-challenge-records`, {});
  }
}
