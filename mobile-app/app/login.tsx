import React, { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';
import { useAuth } from '../src/auth/AuthContext';
import { GoogleSignInButton } from '../src/components/GoogleSignInButton';
import { colors } from '../src/theme/colors';

export default function LoginScreen() {
  const { login, loginWithGoogle, apiBaseUrl, setApiBaseUrl } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showServerConfig, setShowServerConfig] = useState(false);
  const [serverInput, setServerInput] = useState(apiBaseUrl);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async () => {
    setError(null);
    if (!email.trim() || !password) {
      setError('Informe seu e-mail e senha.');
      return;
    }

    setSubmitting(true);
    try {
      if (showServerConfig && serverInput !== apiBaseUrl) {
        await setApiBaseUrl(serverInput);
      }
      await login(email, password);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Não foi possível entrar.';
      setError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  const handleGoogleCredential = async (idToken: string) => {
    setError(null);
    setSubmitting(true);
    try {
      await loginWithGoogle(idToken);
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Não foi possível entrar com o Google.';
      setError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <SafeAreaView style={styles.safe}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      >
        <ScrollView
          contentContainerStyle={styles.container}
          keyboardShouldPersistTaps="handled"
        >
          <View style={styles.brandBlock}>
            <View style={styles.logoCircle}>
              <Ionicons name="business" size={32} color="#FFFFFF" />
            </View>
            <Text style={styles.brandTitle}>BringOver CRM</Text>
            <Text style={styles.brandSubtitle}>
              Gestão de leads e SLA na palma da mão
            </Text>
          </View>

          <View style={styles.card}>
            <Text style={styles.cardTitle}>Entrar na conta</Text>

            {error ? (
              <View style={styles.errorBox}>
                <Ionicons name="alert-circle" size={18} color={colors.danger} />
                <Text style={styles.errorText}>{error}</Text>
              </View>
            ) : null}

            <View style={styles.field}>
              <Text style={styles.label}>E-mail</Text>
              <TextInput
                style={styles.input}
                value={email}
                onChangeText={setEmail}
                placeholder="voce@imobiliaria.com.br"
                placeholderTextColor={colors.slate400}
                keyboardType="email-address"
                autoCapitalize="none"
                autoCorrect={false}
                textContentType="emailAddress"
              />
            </View>

            <View style={styles.field}>
              <Text style={styles.label}>Senha</Text>
              <View style={styles.passwordRow}>
                <TextInput
                  style={[styles.input, styles.passwordInput]}
                  value={password}
                  onChangeText={setPassword}
                  placeholder="••••••••"
                  placeholderTextColor={colors.slate400}
                  secureTextEntry={!showPassword}
                  autoCapitalize="none"
                  textContentType="password"
                  onSubmitEditing={handleSubmit}
                />
                <Pressable
                  style={styles.eyeButton}
                  onPress={() => setShowPassword((prev) => !prev)}
                  hitSlop={10}
                >
                  <Ionicons
                    name={showPassword ? 'eye-off-outline' : 'eye-outline'}
                    size={20}
                    color={colors.slate500}
                  />
                </Pressable>
              </View>
            </View>

            <Pressable
              style={({ pressed }) => [
                styles.submitButton,
                pressed && styles.submitButtonPressed,
                submitting && styles.submitButtonDisabled,
              ]}
              onPress={handleSubmit}
              disabled={submitting}
            >
              {submitting ? (
                <ActivityIndicator color="#FFFFFF" />
              ) : (
                <Text style={styles.submitText}>Entrar</Text>
              )}
            </Pressable>

            <GoogleSignInButton onCredential={(token) => void handleGoogleCredential(token)} />

            <Pressable
              style={styles.serverToggle}
              onPress={() => {
                setServerInput(apiBaseUrl);
                setShowServerConfig((prev) => !prev);
              }}
            >
              <Ionicons name="server-outline" size={16} color={colors.slate500} />
              <Text style={styles.serverToggleText}>
                {showServerConfig ? 'Ocultar servidor' : 'Configurar servidor (iPhone / LAN)'}
              </Text>
            </Pressable>

            {showServerConfig ? (
              <View style={styles.serverBox}>
                <Text style={styles.serverHint}>
                  Padrão no app nativo: https://bringover.duckdns.org. No modo web/PWA, deixe em branco para usar o servidor atual.
                </Text>
                <TextInput
                  style={styles.input}
                  value={serverInput}
                  onChangeText={setServerInput}
                  placeholder="https://bringover.duckdns.org"
                  placeholderTextColor={colors.slate400}
                  autoCapitalize="none"
                  autoCorrect={false}
                />
              </View>
            ) : null}
          </View>
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
    backgroundColor: colors.background,
  },
  flex: {
    flex: 1,
  },
  container: {
    flexGrow: 1,
    justifyContent: 'center',
    padding: 24,
    maxWidth: 460,
    width: '100%',
    alignSelf: 'center',
  },
  brandBlock: {
    alignItems: 'center',
    marginBottom: 28,
  },
  logoCircle: {
    width: 64,
    height: 64,
    borderRadius: 18,
    backgroundColor: colors.brand,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 14,
  },
  brandTitle: {
    fontSize: 26,
    fontWeight: '700',
    color: colors.slate900,
  },
  brandSubtitle: {
    fontSize: 14,
    color: colors.slate500,
    marginTop: 4,
    textAlign: 'center',
  },
  card: {
    backgroundColor: colors.surface,
    borderRadius: 20,
    padding: 22,
    borderWidth: 1,
    borderColor: colors.slate200,
    gap: 16,
  },
  cardTitle: {
    fontSize: 18,
    fontWeight: '700',
    color: colors.slate900,
  },
  errorBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    backgroundColor: colors.dangerSoft,
    padding: 12,
    borderRadius: 12,
  },
  errorText: {
    color: colors.danger,
    fontSize: 13,
    flex: 1,
  },
  field: {
    gap: 6,
  },
  label: {
    fontSize: 13,
    fontWeight: '600',
    color: colors.slate700,
  },
  input: {
    borderWidth: 1,
    borderColor: colors.slate200,
    backgroundColor: colors.background,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 12,
    fontSize: 15,
    color: colors.slate900,
  },
  passwordRow: {
    position: 'relative',
    justifyContent: 'center',
  },
  passwordInput: {
    paddingRight: 44,
  },
  eyeButton: {
    position: 'absolute',
    right: 12,
    padding: 4,
  },
  submitButton: {
    backgroundColor: colors.brand,
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: 4,
  },
  submitButtonPressed: {
    backgroundColor: colors.brandDark,
  },
  submitButtonDisabled: {
    opacity: 0.7,
  },
  submitText: {
    color: '#FFFFFF',
    fontSize: 16,
    fontWeight: '600',
  },
  serverToggle: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingTop: 4,
  },
  serverToggleText: {
    fontSize: 13,
    color: colors.slate500,
  },
  serverBox: {
    gap: 8,
    paddingTop: 4,
  },
  serverHint: {
    fontSize: 12,
    color: colors.slate500,
    lineHeight: 17,
  },
});
