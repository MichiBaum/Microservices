export interface ZoneDto {
  id: number | null;
  name: string;
  email: string;
  ttl: number;
  nameserver: string;
  dnssec: boolean;
  dnssecEmail: string | null;
}

export interface HosttechTokenStatusDto {
  configured: boolean;
}

export interface SaveHosttechTokenRequestDto {
  token: string;
}

export interface HosttechErrorResponseDto {
  code?: string;
  message?: string;
}

export interface AcmeCleanupResultDto {
  scannedZones: number;
  deletedRecords: number;
  failedZones: string[];
}
