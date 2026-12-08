import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { colors } from '../theme/colors';
import { LeadSummary } from '../types/api';

interface SlaBadgeProps {
  lead: LeadSummary;
}

export function SlaBadge({ lead }: SlaBadgeProps) {
  if (lead.status !== 'NEW' || lead.firstContactAt || !lead.slaDeadlineAt) {
    return null;
  }

  const remainingMs = new Date(lead.slaDeadlineAt).getTime() - Date.now();
  const remainingMin = Math.ceil(remainingMs / 60_000);

  if (remainingMin <= 0) {
    return (
      <View style={[styles.badge, { backgroundColor: colors.dangerSoft }]}>
        <Ionicons name="time" size={12} color={colors.danger} />
        <Text style={[styles.text, { color: colors.danger }]}>SLA vencido</Text>
      </View>
    );
  }

  const label =
    remainingMin < 60
      ? `SLA ${remainingMin}m`
      : `SLA ${Math.floor(remainingMin / 60)}h${remainingMin % 60 > 0 ? ` ${remainingMin % 60}m` : ''}`;

  if (remainingMin <= 15) {
    return (
      <View style={[styles.badge, { backgroundColor: colors.warningSoft }]}>
        <Ionicons name="alarm-outline" size={12} color={colors.warning} />
        <Text style={[styles.text, { color: '#B45309' }]}>{label}</Text>
      </View>
    );
  }

  return (
    <View style={[styles.badge, { backgroundColor: colors.brandSoft }]}>
      <Ionicons name="time-outline" size={12} color={colors.brand} />
      <Text style={[styles.text, { color: colors.brand }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 999,
  },
  text: {
    fontSize: 11,
    fontWeight: '700',
  },
});
