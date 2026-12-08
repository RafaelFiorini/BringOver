import React, { useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';
import { apiRequest } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { colors } from '../theme/colors';
import { AvailabilityStatus, UserResponse } from '../types/api';

const STATUS_META: Record<
  AvailabilityStatus,
  { label: string; dot: string; bg: string; text: string; next: AvailabilityStatus }
> = {
  ONLINE: {
    label: 'Online',
    dot: colors.success,
    bg: colors.successSoft,
    text: '#15803D',
    next: 'OFFLINE',
  },
  BUSY: {
    label: 'Ocupado',
    dot: colors.warning,
    bg: colors.warningSoft,
    text: '#B45309',
    next: 'ONLINE',
  },
  OFFLINE: {
    label: 'Offline',
    dot: colors.slate400,
    bg: colors.slate100,
    text: colors.slate700,
    next: 'ONLINE',
  },
};

export function AvailabilityToggle() {
  const { user, refreshUser } = useAuth();
  const [updating, setUpdating] = useState(false);

  if (!user) return null;

  const current = STATUS_META[user.availabilityStatus] ?? STATUS_META.OFFLINE;

  const handleToggle = async () => {
    if (updating) return;
    setUpdating(true);
    try {
      await apiRequest<UserResponse>(`/api/users/${user.id}/availability`, {
        method: 'PATCH',
        body: { availabilityStatus: current.next },
      });
      await refreshUser();
    } catch {
      // ignore transient error
    } finally {
      setUpdating(false);
    }
  };

  return (
    <Pressable
      onPress={handleToggle}
      style={({ pressed }) => [
        styles.pill,
        { backgroundColor: current.bg },
        pressed && styles.pressed,
      ]}
    >
      {updating ? (
        <ActivityIndicator size="small" color={current.text} />
      ) : (
        <View style={[styles.dot, { backgroundColor: current.dot }]} />
      )}
      <Text style={[styles.label, { color: current.text }]}>{current.label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 999,
  },
  pressed: {
    opacity: 0.75,
  },
  dot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  label: {
    fontSize: 12,
    fontWeight: '700',
  },
});
