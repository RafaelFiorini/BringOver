import React from 'react';
import {
  ActivityIndicator,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { ALL_STAGES } from '../constants/leadStages';
import { colors } from '../theme/colors';
import { LeadStatus, LeadSummary } from '../types/api';

interface MoveStageModalProps {
  lead: LeadSummary | null;
  submitting: boolean;
  onClose: () => void;
  onSelectStage: (status: LeadStatus) => void;
}

export function MoveStageModal({
  lead,
  submitting,
  onClose,
  onSelectStage,
}: MoveStageModalProps) {
  if (!lead) return null;

  return (
    <Modal visible={Boolean(lead)} transparent animationType="slide" onRequestClose={onClose}>
      <Pressable style={styles.backdrop} onPress={onClose}>
        <Pressable style={styles.sheet} onPress={(e) => e.stopPropagation?.()}>
          <View style={styles.handle} />
          <View style={styles.header}>
            <View style={styles.headerInfo}>
              <Text style={styles.title}>Mover lead de fase</Text>
              <Text style={styles.subtitle} numberOfLines={1}>
                {lead.fullName}
              </Text>
            </View>
            <Pressable onPress={onClose} hitSlop={10}>
              <Ionicons name="close" size={22} color={colors.slate500} />
            </Pressable>
          </View>

          {submitting ? (
            <View style={styles.loading}>
              <ActivityIndicator size="large" color={colors.brand} />
              <Text style={styles.loadingText}>Atualizando etapa...</Text>
            </View>
          ) : (
            <ScrollView style={styles.list} showsVerticalScrollIndicator={false}>
              {ALL_STAGES.map((stage) => {
                const isCurrent = stage.key === lead.status;
                return (
                  <Pressable
                    key={stage.key}
                    disabled={isCurrent}
                    onPress={() => onSelectStage(stage.key)}
                    style={({ pressed }) => [
                      styles.option,
                      isCurrent && styles.optionCurrent,
                      pressed && !isCurrent && styles.optionPressed,
                    ]}
                  >
                    <View style={[styles.dot, { backgroundColor: stage.color }]} />
                    <Text style={[styles.optionLabel, isCurrent && styles.optionLabelCurrent]}>
                      {stage.label}
                    </Text>
                    {isCurrent ? (
                      <Text style={styles.currentTag}>Atual</Text>
                    ) : (
                      <Ionicons name="chevron-forward" size={18} color={colors.slate400} />
                    )}
                  </Pressable>
                );
              })}
            </ScrollView>
          )}
        </Pressable>
      </Pressable>
    </Modal>
  );
}

const styles = StyleSheet.create({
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
    maxHeight: '78%',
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
    marginBottom: 14,
  },
  headerInfo: {
    flex: 1,
    marginRight: 12,
  },
  title: {
    fontSize: 17,
    fontWeight: '700',
    color: colors.slate900,
  },
  subtitle: {
    fontSize: 13,
    color: colors.slate500,
    marginTop: 2,
  },
  list: {
    maxHeight: 380,
  },
  option: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingVertical: 14,
    paddingHorizontal: 12,
    borderRadius: 12,
    marginBottom: 4,
  },
  optionPressed: {
    backgroundColor: colors.slate100,
  },
  optionCurrent: {
    backgroundColor: colors.brandSoft,
  },
  dot: {
    width: 10,
    height: 10,
    borderRadius: 5,
  },
  optionLabel: {
    flex: 1,
    fontSize: 15,
    fontWeight: '600',
    color: colors.slate900,
  },
  optionLabelCurrent: {
    color: colors.brand,
  },
  currentTag: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.brand,
  },
  loading: {
    paddingVertical: 32,
    alignItems: 'center',
    gap: 10,
  },
  loadingText: {
    fontSize: 14,
    color: colors.slate500,
  },
});
