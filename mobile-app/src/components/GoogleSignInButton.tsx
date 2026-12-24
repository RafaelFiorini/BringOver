export interface GoogleSignInButtonProps {
  onCredential: (idToken: string) => void;
}

export function GoogleSignInButton(_props: GoogleSignInButtonProps) {
  // Native Google Sign-In uses platform-specific OAuth Client IDs (added when building Play Store/App Store releases).
  return null;
}
