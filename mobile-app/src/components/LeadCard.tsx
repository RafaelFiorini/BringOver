import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import {
  formatRelativeTime,
  getStageConfig,
  SOURCE_LABELS,
} from '../constants/leadStages';
import { colors } from '../theme/colors';
import { LeadSummary } from '../types/api';
import { SlaBadge } from './SlaBadge';

interface LeadCardProps {
  lead: LeadSummary;
  showStageChip?: boolean;
  showBroker?: boolean;
  onPress: () => void;
  onMoveStage: () => void;
}

export function LeadCard({
  lead,
  showStageChip = false,
  showBroker = false,
  onPress,
  onMoveStage,
}: LeadCardProps) {
  const stage = getStageConfig(lead.status);
  const hasPendingDuplicate = lead.duplicateStatus === 'PENDING_REVIEW';

  return (
    <Pressable
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.cardPressed]}
    >
      <View style={styles.topRow}>
        <Text style={styles.name} numberOfLines={1}>
          {lead.fullName}
        </Text>
        <Text style={styles.time}>{formatRelativeTime(lead.createdAt)}</Text>
      </View>

      <View style={styles.metaRow}>
        <Ionicons name="call-outline" size={13} color={colors.slate500} />
        <Text style={styles.phone}>{lead.phoneE164}</Text>
        <Text style={styles.dot}>•</Text>
        <Text style={styles.source}>{SOURCE_LABELS[lead.source] ?? lead.source}</Text>
      </View>

      {lead.targetRegion || lead.propertyInterestType ? (
        <Text style={styles.interest} numberOfLines={1}>
          {[lead.propertyInterestType, lead.targetRegion].filter(Boolean).join(' • ')}
        </Text>
      ) : null}

      <View style={styles.badgesRow}>
        {showStageChip ? (
          <View style={[styles.stageChip, { backgroundColor: stage.bg }]}>
            <View style={[styles.stageDot, { backgroundColor: stage.color }]} />
            <Text style={[styles.stageText, { color: stage.color }]}>{stage.label}</Text>
          </View>
        ) : null}

        <SlaBadge lead={lead} />

        {hasPendingDuplicate ? (
          <View style={styles.dupBadge}>
            <Ionicons name="warning-outline" size={12} color="#B45309" />
            <Text style={styles.dupText}>Duplicidade</Text>
          </View>
        ) : null}
      </View>

      <View style={styles.footerRow}>
        {showBroker ? (
          <View style={styles.brokerChip}>
            <Ionicons name="person-outline" size={12} color={colors.slate500} />
            <Text style={styles.brokerText} numberOfLines={1}>
              {lead.assignedBroker ? lead.assignedBroker.fullName : 'Na fila'}
            </Text>
          </View>
        ) : (
          <View />
        )}

        <Pressable
          onPress={(e) => {
            e.stopPropagation?.();
            onMoveStage();
          }}
          style={({ pressed }) => [styles.moveBtn, pressed && styles.moveBtnPressed]}
          hitSlop={6}
        >
          <Ionicons name="swap-horizontal-outline" size={14} color={colors.brand} />
          <Text style={styles.moveBtnText}>Mover fase</Text>
        </Pressable>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: colors.surface,
    borderRadius: 16,
    padding: 14,
    borderWidth: 1,
    borderColor: colors.slate200,
    gap: 8,
  },
  cardPressed: {
    backgroundColor: '#F8FAFC',
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  name: {
    flex: 1,
    fontSize: 15,
    fontWeight: '700',
    color: colors.slate900,
  },
  time: {
    fontSize: 11,
    color: colors.slate400,
    fontWeight: '500',
  },
  metaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
  },
  phone: {
    fontSize: 13,
    color: colors.slate700,
    fontWeight: '500',
  },
  dot: {
    color: colors.slate400,
    fontSize: 12,
  },
  source: {
    fontSize: 12,
    color: colors.slate500,
  },
  interest: {
    fontSize: 12,
    color: colors.slate500,
  },
  badgesRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  stageChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 999,
  },
  stageDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
  },
  stageText: {
    fontSize: 11,
    fontWeight: '700',
  },
  dupBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    backgroundColor: colors.warningSoft,
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 999,
  },
  dupText: {
    fontSize: 11,
    fontWeight: '700',
    color: '#B45309',
  },
  footerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingTop: 6,
    borderTopWidth: 1,
    borderTopColor: colors.slate100,
  },
  brokerChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    flex: 1,
    marginRight: 8,
  },
  brokerText: {
    fontSize: 12,
    color: colors.slate500,
    fontWeight: '500',
  },
  moveBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    backgroundColor: colors.brandSoft,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 10,
  },
  moveBtnPressed: {
    opacity: 0.75,
  },
  moveBtnText: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.brand,
  },
});
