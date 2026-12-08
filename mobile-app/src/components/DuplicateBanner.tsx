import React from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { getStageConfig } from '../constants/leadStages';
import { colors } from '../theme/colors';
import { DuplicateAlert, DuplicateResolution } from '../types/api';

interface DuplicateBannerProps {
  alert: DuplicateAlert;
  resolvingMatchId: number | null;
  onResolve: (matchId: number, resolution: Exclude<DuplicateResolution, 'PENDING'>) => void;
  onOpenRelatedLead: (relatedLeadId: number) => void;
}

const RESOLUTION_LABELS: Record<DuplicateResolution, string> = {
  PENDING: 'Pendente',
  SAME_HOUSEHOLD: 'Mesmo casal / família',
  SAME_PERSON: 'Mesma pessoa',
  DIFFERENT_PERSON: 'Pessoa diferente',
};

export function DuplicateBanner({
  alert,
  resolvingMatchId,
  onResolve,
  onOpenRelatedLead,
}: DuplicateBannerProps) {
  if (!alert.matches || alert.matches.length === 0) return null;

  const isPending = alert.pendingReview;

  return (
    <View style={[styles.container, isPending ? styles.containerWarn : styles.containerInfo]}>
      <View style={styles.headerRow}>
        <Ionicons
          name={isPending ? 'warning' : 'people-outline'}
          size={18}
          color={isPending ? '#B45309' : colors.brand}
        />
        <Text style={[styles.title, { color: isPending ? '#92400E' : colors.brandDark }]}>
          {isPending ? 'Alerta de possível duplicidade' : 'Vínculo de telefone/e-mail'}
        </Text>
      </View>

      {alert.message ? (
        <Text style={[styles.message, { color: isPending ? '#92400E' : colors.slate700 }]}>
          {alert.message}
        </Text>
      ) : null}

      {alert.matches.map((match) => {
        const relatedStage = getStageConfig(match.relatedLeadStatus);
        const busy = resolvingMatchId === match.matchId;

        return (
          <View key={match.matchId} style={styles.matchCard}>
            <View style={styles.matchTop}>
              <Pressable
                style={styles.matchTitleBtn}
                onPress={() => onOpenRelatedLead(match.relatedLeadId)}
              >
                <Text style={styles.matchName} numberOfLines={1}>
                  {match.relatedLeadName}
                </Text>
                <Ionicons name="open-outline" size={14} color={colors.brand} />
              </Pressable>
              <View style={[styles.stageChip, { backgroundColor: relatedStage.bg }]}>
                <Text style={[styles.stageChipText, { color: relatedStage.color }]}>
                  {relatedStage.shortLabel}
                </Text>
              </View>
            </View>

            <Text style={styles.matchMeta}>
              Mesmo {match.matchField === 'PHONE' ? 'telefone' : 'e-mail'}
              {match.relatedLeadBroker ? ` • Corretor: ${match.relatedLeadBroker.fullName}` : ''}
            </Text>

            {match.resolution === 'PENDING' ? (
              busy ? (
                <View style={styles.busyRow}>
                  <ActivityIndicator size="small" color={colors.brand} />
                  <Text style={styles.busyText}>Salvando classificação...</Text>
                </View>
              ) : (
                <View style={styles.actionsRow}>
                  <Pressable
                    onPress={() => onResolve(match.matchId, 'SAME_HOUSEHOLD')}
                    style={({ pressed }) => [styles.actionBtn, styles.actionPrimary, pressed && styles.pressed]}
                  >
                    <Text style={styles.actionPrimaryText}>Casal / Família</Text>
                  </Pressable>
                  <Pressable
                    onPress={() => onResolve(match.matchId, 'SAME_PERSON')}
                    style={({ pressed }) => [styles.actionBtn, styles.actionNeutral, pressed && styles.pressed]}
                  >
                    <Text style={styles.actionNeutralText}>Mesma pessoa</Text>
                  </Pressable>
                  <Pressable
                    onPress={() => onResolve(match.matchId, 'DIFFERENT_PERSON')}
                    style={({ pressed }) => [styles.actionBtn, styles.actionNeutral, pressed && styles.pressed]}
                  >
                    <Text style={styles.actionNeutralText}>Outra pessoa</Text>
                  </Pressable>
                </View>
              )
            ) : (
              <View style={styles.resolvedRow}>
                <Ionicons name="checkmark-circle" size={14} color={colors.success} />
                <Text style={styles.resolvedText}>
                  Classificado: {RESOLUTION_LABELS[match.resolution]}
                </Text>
              </View>
            )}
          </View>
        );
      })}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    borderRadius: 16,
    padding: 14,
    borderWidth: 1,
    gap: 10,
  },
  containerWarn: {
    backgroundColor: '#FFFBEB',
    borderColor: '#FDE68A',
  },
  containerInfo: {
    backgroundColor: colors.brandSoft,
    borderColor: '#BFDBFE',
  },
  headerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  title: {
    fontSize: 14,
    fontWeight: '700',
  },
  message: {
    fontSize: 12,
    lineHeight: 17,
  },
  matchCard: {
    backgroundColor: colors.surface,
    borderRadius: 12,
    padding: 12,
    borderWidth: 1,
    borderColor: colors.slate200,
    gap: 6,
  },
  matchTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  matchTitleBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    flex: 1,
  },
  matchName: {
    fontSize: 14,
    fontWeight: '700',
    color: colors.brand,
  },
  stageChip: {
    paddingHorizontal: 8,
    paddingVertical: 2,
    borderRadius: 999,
  },
  stageChipText: {
    fontSize: 11,
    fontWeight: '700',
  },
  matchMeta: {
    fontSize: 12,
    color: colors.slate500,
  },
  actionsRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
    marginTop: 4,
  },
  actionBtn: {
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 9,
  },
  actionPrimary: {
    backgroundColor: colors.brand,
  },
  actionPrimaryText: {
    color: '#FFFFFF',
    fontSize: 12,
    fontWeight: '700',
  },
  actionNeutral: {
    backgroundColor: colors.slate100,
  },
  actionNeutralText: {
    color: colors.slate700,
    fontSize: 12,
    fontWeight: '600',
  },
  pressed: {
    opacity: 0.75,
  },
  busyRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    paddingVertical: 4,
  },
  busyText: {
    fontSize: 12,
    color: colors.slate500,
  },
  resolvedRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    marginTop: 2,
  },
  resolvedText: {
    fontSize: 12,
    fontWeight: '600',
    color: colors.success,
  },
});
