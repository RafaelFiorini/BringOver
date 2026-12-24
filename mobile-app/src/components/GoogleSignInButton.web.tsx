import React, { useEffect, useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { apiRequest } from '../api/client';
import { colors } from '../theme/colors';

interface AuthConfigResponse {
  googleLoginEnabled: boolean;
  googleClientId: string | null;
}

export interface GoogleSignInButtonProps {
  onCredential: (idToken: string) => void;
}

interface GoogleGsiWindow extends Window {
  google?: {
    accounts?: {
      id?: {
        initialize: (config: {
          client_id: string;
          callback: (response: { credential?: string }) => void;
        }) => void;
        renderButton: (parent: HTMLElement, options: Record<string, string | number>) => void;
      };
    };
  };
}

export function GoogleSignInButton({ onCredential }: GoogleSignInButtonProps) {
  const [clientId, setClientId] = useState<string | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const callbackRef = useRef(onCredential);
  callbackRef.current = onCredential;

  useEffect(() => {
    let active = true;
    apiRequest<AuthConfigResponse>('/api/auth/config', { skipAuth: true })
      .then((cfg) => {
        if (active && cfg.googleLoginEnabled && cfg.googleClientId) {
          setClientId(cfg.googleClientId);
        }
      })
      .catch(() => {
        // hide if unavailable
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!clientId || typeof window === 'undefined') return;
    const win = window as GoogleGsiWindow;

    const initButton = () => {
      const gsi = win.google?.accounts?.id;
      if (!gsi || !containerRef.current) return;
      containerRef.current.innerHTML = '';
      gsi.initialize({
        client_id: clientId,
        callback: (response) => {
          if (response.credential) {
            callbackRef.current(response.credential);
          }
        },
      });
      gsi.renderButton(containerRef.current, {
        theme: 'outline',
        size: 'large',
        text: 'signin_with',
        shape: 'rectangular',
        width: 300,
        locale: 'pt-BR',
      });
    };

    if (win.google?.accounts?.id) {
      initButton();
      return;
    }

    const existing = document.querySelector<HTMLScriptElement>(
      'script[src="https://accounts.google.com/gsi/client"]'
    );
    if (existing) {
      existing.addEventListener('load', initButton);
      return () => existing.removeEventListener('load', initButton);
    }

    const script = document.createElement('script');
    script.src = 'https://accounts.google.com/gsi/client';
    script.async = true;
    script.defer = true;
    script.onload = initButton;
    document.head.appendChild(script);
  }, [clientId]);

  if (!clientId) return null;

  return (
    <View style={styles.wrap}>
      <View style={styles.dividerRow}>
        <View style={styles.line} />
        <Text style={styles.orText}>OU</Text>
        <View style={styles.line} />
      </View>
      <div
        ref={containerRef}
        style={{ display: 'flex', justifyContent: 'center', width: '100%' }}
      />
      <Text style={styles.hint}>
        Acesso permitido apenas para e-mails cadastrados no CRM.
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    gap: 10,
    marginTop: 4,
  },
  dividerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  line: {
    flex: 1,
    height: 1,
    backgroundColor: colors.slate200,
  },
  orText: {
    fontSize: 11,
    fontWeight: '700',
    color: colors.slate400,
  },
  hint: {
    fontSize: 11,
    color: colors.slate400,
    textAlign: 'center',
  },
});
