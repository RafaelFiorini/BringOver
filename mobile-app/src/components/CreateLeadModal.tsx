import React, { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { colors } from '../theme/colors';
import { CreateLeadPayload } from '../types/api';

interface CreateLeadModalProps {
  visible: boolean;
  submitting: boolean;
  error: string | null;
  onClose: () => void;
  onSubmit: (payload: CreateLeadPayload) => void;
}

export function CreateLeadModal({
  visible,
  submitting,
  error,
  onClose,
  onSubmit,
}: CreateLeadModalProps) {
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [targetRegion, setTargetRegion] = useState('');
  const [propertyInterestType, setPropertyInterestType] = useState('');
  const [localError, setLocalError] = useState<string | null>(null);

  const resetAndClose = () => {
    setFullName('');
    setPhone('');
    setEmail('');
    setTargetRegion('');
    setPropertyInterestType('');
    setLocalError(null);
    onClose();
  };

  const handleSave = () => {
    setLocalError(null);
    if (!fullName.trim() || !phone.trim()) {
      setLocalError('Nome e telefone são obrigatórios.');
      return;
    }
    onSubmit({
      fullName: fullName.trim(),
      phone: phone.trim(),
      email: email.trim() || undefined,
      source: 'MANUAL',
      targetRegion: targetRegion.trim() || undefined,
      propertyInterestType: propertyInterestType.trim() || undefined,
    });
  };

  const displayedError = localError || error;

  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={resetAndClose}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      >
        <Pressable style={styles.backdrop} onPress={resetAndClose}>
          <Pressable style={styles.sheet} onPress={(e) => e.stopPropagation?.()}>
            <View style={styles.handle} />
            <View style={styles.header}>
              <Text style={styles.title}>Novo Lead</Text>
              <Pressable onPress={resetAndClose} hitSlop={10}>
                <Ionicons name="close" size={22} color={colors.slate500} />
              </Pressable>
            </View>

            <ScrollView keyboardShouldPersistTaps="handled" showsVerticalScrollIndicator={false}>
              <Text style={styles.hint}>
                Apenas nome e telefone são obrigatórios. Telefones repetidos (ex.: casal) não são bloqueados — o sistema apenas sinaliza o alerta.
              </Text>

              {displayedError ? (
                <View style={styles.errorBox}>
                  <Ionicons name="alert-circle" size={16} color={colors.danger} />
                  <Text style={styles.errorText}>{displayedError}</Text>
                </View>
              ) : null}

              <View style={styles.field}>
                <Text style={styles.label}>Nome completo *</Text>
                <TextInput
                  style={styles.input}
                  value={fullName}
                  onChangeText={setFullName}
                  placeholder="Ex.: Maria Oliveira"
                  placeholderTextColor={colors.slate400}
                />
              </View>

              <View style={styles.field}>
                <Text style={styles.label}>Telefone / WhatsApp *</Text>
                <TextInput
                  style={styles.input}
                  value={phone}
                  onChangeText={setPhone}
                  placeholder="(11) 99999-9999"
                  placeholderTextColor={colors.slate400}
                  keyboardType="phone-pad"
                />
              </View>

              <View style={styles.field}>
                <Text style={styles.label}>E-mail (opcional)</Text>
                <TextInput
                  style={styles.input}
                  value={email}
                  onChangeText={setEmail}
                  placeholder="maria@email.com"
                  placeholderTextColor={colors.slate400}
                  keyboardType="email-address"
                  autoCapitalize="none"
                />
              </View>

              <View style={styles.row}>
                <View style={[styles.field, styles.half]}>
                  <Text style={styles.label}>Interesse</Text>
                  <TextInput
                    style={styles.input}
                    value={propertyInterestType}
                    onChangeText={setPropertyInterestType}
                    placeholder="Apto 3 dorm"
                    placeholderTextColor={colors.slate400}
                  />
                </View>
                <View style={[styles.field, styles.half]}>
                  <Text style={styles.label}>Região</Text>
                  <TextInput
                    style={styles.input}
                    value={targetRegion}
                    onChangeText={setTargetRegion}
                    placeholder="Zona Sul"
                    placeholderTextColor={colors.slate400}
                  />
                </View>
              </View>

              <Pressable
                onPress={handleSave}
                disabled={submitting}
                style={({ pressed }) => [
                  styles.submitBtn,
                  pressed && styles.submitBtnPressed,
                  submitting && styles.submitBtnDisabled,
                ]}
              >
                {submitting ? (
                  <ActivityIndicator color="#FFFFFF" />
                ) : (
                  <Text style={styles.submitText}>Cadastrar Lead</Text>
                )}
              </Pressable>
            </ScrollView>
          </Pressable>
        </Pressable>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  backdrop: {
    flex: 1,
    backgroundColor: 'rgba(15, 23, 42, 0.45)',
    justifyContent: 'flex-end',
  },
  sheet: {
    backgroundColor: colors.surface,
    borderTopLeftRadius: 24,
    borderTopRightRadius: 24,
    paddingHorizontal: 20,
    paddingTop: 10,
    paddingBottom: 28,
    maxHeight: '88%',
  },
  handle: {
    width: 40,
    height: 4,
    borderRadius: 2,
    backgroundColor: colors.slate200,
    alignSelf: 'center',
    marginBottom: 14,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 10,
  },
  title: {
    fontSize: 18,
    fontWeight: '700',
    color: colors.slate900,
  },
  hint: {
    fontSize: 12,
    color: colors.slate500,
    lineHeight: 17,
    marginBottom: 14,
  },
  errorBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    backgroundColor: colors.dangerSoft,
    padding: 10,
    borderRadius: 10,
    marginBottom: 12,
  },
  errorText: {
    color: colors.danger,
    fontSize: 13,
    flex: 1,
  },
  field: {
    gap: 5,
    marginBottom: 12,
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
    paddingHorizontal: 13,
    paddingVertical: 11,
    fontSize: 15,
    color: colors.slate900,
  },
  row: {
    flexDirection: 'row',
    gap: 10,
  },
  half: {
    flex: 1,
  },
  submitBtn: {
    backgroundColor: colors.brand,
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
    marginTop: 6,
  },
  submitBtnPressed: {
    backgroundColor: colors.brandDark,
  },
  submitBtnDisabled: {
    opacity: 0.7,
  },
  submitText: {
    color: '#FFFFFF',
    fontSize: 15,
    fontWeight: '700',
  },
});
