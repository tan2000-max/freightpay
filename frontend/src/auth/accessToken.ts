let currentAccessToken: string | null = null;

export function getAccessToken() {
  return currentAccessToken;
}

export function setAccessToken(value: string | null) {
  currentAccessToken = value;
}
