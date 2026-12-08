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
import { colors } from '../theme/colors';
import { UserResponse } from '../types/api';

interface AssignBrokerModalProps {
  visible: boolean;
  brokers: UserResponse[];
  currentBrokerId: number | null;
  submitting: boolean;
  onClose: () => void;
  onAssign: (brokerId: number) => void;
  onAutoRoute: () => void;
}

export function AssignBrokerModal({
  visible,
  brokers,
  currentBrokerId,
  submitting,
  onClose,
  onAssign,
  onAutoRoute,
}: AssignBrokerModalProps) {
  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={onClose}>
      <Pressable style={styles.backdrop} onPress={onClose}>
        <Pressable style={styles.sheet} onPress={(e) => e.stopPropagation?.()}>
          <View style={styles.handle} />
          <View style={styles.header}>
            <Text style={styles.title}>Atribuir corretor</Text>
            <Pressable onPress={onClose} hitSlop={10}>
              <Ionicons name="close" size={22} color={colors.slate500} />
            </Pressable>
          </View>

          <Pressable
            onPress={onAutoRoute}
            disabled={submitting}
            style={({ pressed }) => [styles.autoBtn, pressed && styles.pressed]}
          >
            <Ionicons name="flash-outline" size={18} color={colors.brand} />
            <Text style={styles.autoBtnText}>Rodar roteamento automático</Text>
          </Pressable>

          {submitting ? (
            <View style={styles.loading}>
              <ActivityIndicator size="large" color={colors.brand} />
            </View>
          ) : (
            <ScrollView style={styles.list} showsVerticalScrollIndicator={false}>
              {brokers.map((broker) => {
                const isCurrent = broker.id === currentBrokerId;
                const online = broker.availabilityStatus === 'ONLINE';
                return (
                  <Pressable
                    key={broker.id}
                    disabled={isCurrent}
                    onPress={() => onAssign(broker.id)}
                    style={({ pressed }) => [
                      styles.row,
                      isCurrent && styles.rowCurrent,
                      pressed && !isCurrent && styles.rowPressed,
                    ]}
                  >
                    <View
                      style={[
                        styles.statusDot,
                        { backgroundColor: online ? colors.success : colors.slate400 },
                      ]}
                    />
                    <View style={styles.brokerInfo}>
                      <Text style={styles.brokerName}>{broker.fullName}</Text>
                      <Text style={styles.brokerSub}>
                        {broker.role} • {broker.availabilityStatus}
                      </Text>
                    </View>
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
    gap: 12,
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
  autoBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    backgroundColor: colors.brandSoft,
    paddingVertical: 12,
    borderRadius: 12,
  },
  autoBtnText: {
    fontSize: 14,
    fontWeight: '700',
    color: colors.brand,
  },
  pressed: { opacity: 0.75 },
  loading: { paddingVertical: 28, alignItems: 'center' },
  list: { maxHeight: 340 },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
    paddingVertical: 12,
    paddingHorizontal: 10,
    borderRadius: 12,
  },
  rowCurrent: { backgroundColor: colors.brandSoft },
  rowPressed: { backgroundColor: colors.slate100 },
  statusDot: { width: 9, height: 9, borderRadius: 4.5 },
  brokerInfo: { flex: 1 },
  brokerName: { fontSize: 15, fontWeight: '600', color: colors.slate900 },
  brokerSub: { fontSize: 12, color: colors.slate500 },
  currentTag: { fontSize: 12, fontWeight: '700', color: colors.brand },
});
