export interface Authentication {
  username: string;
  password: string;
}

export interface AuthenticationResponse {
  username: string;
  accessToken: string;
  refreshToken: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface LogoutRequest {
  refreshToken: string;
}

export interface Register {
  username: string;
  email: string;
  password: string;
}

export interface RegisterResponse {
  state: RegisterState,
  username: string,
  email: string
}
export enum RegisterState {
  SUCCESS,
  ERROR
}
