import React, { useState } from 'react';
import {
  ActivityIndicator,
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { colors } from '../theme/colors';

interface NoteModalProps {
  visible: boolean;
  submitting: boolean;
  onClose: () => void;
  onSubmit: (note: string) => void;
}

export function NoteModal({ visible, submitting, onClose, onSubmit }: NoteModalProps) {
  const [text, setText] = useState('');

  const handleClose = () => {
    setText('');
    onClose();
  };

  const handleSave = () => {
    const trimmed = text.trim();
    if (!trimmed) return;
    onSubmit(trimmed);
    setText('');
  };

  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={handleClose}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      >
        <Pressable style={styles.backdrop} onPress={handleClose}>
          <Pressable style={styles.sheet} onPress={(e) => e.stopPropagation?.()}>
            <View style={styles.handle} />
            <View style={styles.header}>
              <Text style={styles.title}>Nova nota de atendimento</Text>
              <Pressable onPress={handleClose} hitSlop={10}>
                <Ionicons name="close" size={22} color={colors.slate500} />
              </Pressable>
            </View>

            <TextInput
              style={styles.textarea}
              value={text}
              onChangeText={setText}
              placeholder="Ex.: Cliente prefere visita no sábado de manhã, busca 3 quartos com varanda..."
              placeholderTextColor={colors.slate400}
              multiline
              numberOfLines={4}
              textAlignVertical="top"
              autoFocus
            />

            <Pressable
              onPress={handleSave}
              disabled={submitting || !text.trim()}
              style={({ pressed }) => [
                styles.submitBtn,
                pressed && styles.submitBtnPressed,
                (submitting || !text.trim()) && styles.submitBtnDisabled,
              ]}
            >
              {submitting ? (
                <ActivityIndicator color="#FFFFFF" />
              ) : (
                <Text style={styles.submitText}>Salvar Nota</Text>
              )}
            </Pressable>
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
    gap: 14,
  },
  handle: {
    width: 40,
    height: 4,
    borderRadius: 2,
    backgroundColor: colors.slate200,
    alignSelf: 'center',
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  title: {
    fontSize: 17,
    fontWeight: '700',
    color: colors.slate900,
  },
  textarea: {
    borderWidth: 1,
    borderColor: colors.slate200,
    backgroundColor: colors.background,
    borderRadius: 14,
    padding: 14,
    fontSize: 15,
    color: colors.slate900,
    minHeight: 110,
  },
  submitBtn: {
    backgroundColor: colors.brand,
    borderRadius: 12,
    paddingVertical: 14,
    alignItems: 'center',
  },
  submitBtnPressed: {
    backgroundColor: colors.brandDark,
  },
  submitBtnDisabled: {
    opacity: 0.6,
  },
  submitText: {
    color: '#FFFFFF',
    fontSize: 15,
    fontWeight: '700',
  },
});
