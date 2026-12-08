import React, { useMemo, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  RefreshControl,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '../../src/api/client';
import { formatRelativeTime } from '../../src/constants/leadStages';
import { colors } from '../../src/theme/colors';
import { NotificationInbox, NotificationItem } from '../../src/types/api';

type FilterTab = 'ALL' | 'UNREAD';

function getTypeStyle(type: string): {
  icon: keyof typeof Ionicons.glyphMap;
  color: string;
  bg: string;
} {
  switch (type) {
    case 'SLA_WARNING':
      return { icon: 'alarm-outline', color: '#B45309', bg: colors.warningSoft };
    case 'SLA_BREACHED':
      return { icon: 'alert-circle', color: colors.danger, bg: colors.dangerSoft };
    case 'SLA_ESCALATED':
      return { icon: 'shield-outline', color: colors.danger, bg: colors.dangerSoft };
    case 'SLA_REASSIGNED':
      return { icon: 'swap-horizontal', color: colors.brand, bg: colors.brandSoft };
    case 'WHATSAPP_IN':
      return { icon: 'logo-whatsapp', color: colors.success, bg: colors.successSoft };
    case 'NEW_LEAD':
    default:
      return { icon: 'sparkles-outline', color: colors.brand, bg: colors.brandSoft };
  }
}

export default function NotificationsScreen() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const [filter, setFilter] = useState<FilterTab>('ALL');

  const inboxQuery = useQuery({
    queryKey: ['mobile-notifications'],
    refetchInterval: 20_000,
    queryFn: () => apiRequest<NotificationInbox>('/api/notifications?limit=40'),
  });

  const markReadMutation = useMutation({
    mutationFn: (id: number) =>
      apiRequest<NotificationItem>(`/api/notifications/${id}/read`, { method: 'PATCH' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['mobile-notifications'] });
    },
  });

  const markAllReadMutation = useMutation({
    mutationFn: () =>
      apiRequest<{ markedRead: number }>('/api/notifications/read-all', { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['mobile-notifications'] });
    },
  });

  const items = inboxQuery.data?.items ?? [];
  const unreadCount = inboxQuery.data?.unreadCount ?? 0;

  const visibleItems = useMemo(
    () => (filter === 'UNREAD' ? items.filter((n) => !n.read) : items),
    [items, filter]
  );

  const handleOpenNotification = (item: NotificationItem) => {
    if (!item.read) {
      markReadMutation.mutate(item.id);
    }
    if (item.leadId) {
      router.push(`/leads/${item.leadId}`);
    }
  };

  return (
    <SafeAreaView style={styles.safe} edges={['top']}>
      <View style={styles.header}>
        <View style={styles.headerLeft}>
          <Text style={styles.title}>Alertas</Text>
          {unreadCount > 0 ? (
            <View style={styles.unreadPill}>
              <Text style={styles.unreadPillText}>{unreadCount} não lida(s)</Text>
            </View>
          ) : null}
        </View>

        {unreadCount > 0 ? (
          <Pressable
            onPress={() => markAllReadMutation.mutate()}
            disabled={markAllReadMutation.isPending}
            style={({ pressed }) => [styles.markAllBtn, pressed && styles.pressed]}
          >
            <Ionicons name="checkmark-done-outline" size={15} color={colors.brand} />
            <Text style={styles.markAllText}>Marcar todas</Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.filterRow}>
        <Pressable
          onPress={() => setFilter('ALL')}
          style={[styles.filterChip, filter === 'ALL' && styles.filterChipActive]}
        >
          <Text style={[styles.filterText, filter === 'ALL' && styles.filterTextActive]}>
            Todas ({items.length})
          </Text>
        </Pressable>
        <Pressable
          onPress={() => setFilter('UNREAD')}
          style={[styles.filterChip, filter === 'UNREAD' && styles.filterChipActive]}
        >
          <Text style={[styles.filterText, filter === 'UNREAD' && styles.filterTextActive]}>
            Não lidas ({unreadCount})
          </Text>
        </Pressable>
      </View>

      {inboxQuery.isLoading ? (
        <View style={styles.center}>
          <ActivityIndicator size="large" color={colors.brand} />
        </View>
      ) : (
        <FlatList
          data={visibleItems}
          keyExtractor={(item) => String(item.id)}
          contentContainerStyle={styles.listContent}
          refreshControl={
            <RefreshControl
              refreshing={inboxQuery.isRefetching}
              onRefresh={() => void inboxQuery.refetch()}
              tintColor={colors.brand}
            />
          }
          ListEmptyComponent={
            <View style={styles.emptyBox}>
              <Ionicons name="notifications-off-outline" size={34} color={colors.slate400} />
              <Text style={styles.emptyTitle}>
                {filter === 'UNREAD'
                  ? 'Nenhuma notificação pendente'
                  : 'Você ainda não tem alertas'}
              </Text>
              <Text style={styles.emptySub}>
                Novos leads atribuídos, avisos de SLA e mensagens recebidas aparecerão aqui.
              </Text>
            </View>
          }
          renderItem={({ item }) => {
            const typeStyle = getTypeStyle(item.type);
            return (
              <Pressable
                onPress={() => handleOpenNotification(item)}
                style={({ pressed }) => [
                  styles.card,
                  !item.read && styles.cardUnread,
                  pressed && styles.pressed,
                ]}
              >
                <View style={[styles.iconBox, { backgroundColor: typeStyle.bg }]}>
                  <Ionicons name={typeStyle.icon} size={18} color={typeStyle.color} />
                </View>

                <View style={styles.cardBody}>
                  <View style={styles.cardTop}>
                    <Text style={[styles.cardTitle, !item.read && styles.cardTitleUnread]} numberOfLines={1}>
                      {item.title}
                    </Text>
                    <Text style={styles.cardTime}>{formatRelativeTime(item.createdAt)}</Text>
                  </View>

                  <Text style={styles.cardMessage} numberOfLines={3}>
                    {item.message}
                  </Text>

                  {item.leadId ? (
                    <View style={styles.openLeadRow}>
                      <Text style={styles.openLeadText}>Abrir lead #{item.leadId}</Text>
                      <Ionicons name="chevron-forward" size={14} color={colors.brand} />
                    </View>
                  ) : null}
                </View>

                {!item.read ? <View style={styles.unreadDot} /> : null}
              </Pressable>
            );
          }}
        />
      )}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
    backgroundColor: colors.background,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 16,
    paddingTop: 10,
    paddingBottom: 10,
  },
  headerLeft: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  title: {
    fontSize: 24,
    fontWeight: '800',
    color: colors.slate900,
  },
  unreadPill: {
    backgroundColor: colors.dangerSoft,
    paddingHorizontal: 9,
    paddingVertical: 3,
    borderRadius: 999,
  },
  unreadPillText: {
    fontSize: 11,
    fontWeight: '700',
    color: colors.danger,
  },
  markAllBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    backgroundColor: colors.brandSoft,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 10,
  },
  markAllText: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.brand,
  },
  filterRow: {
    flexDirection: 'row',
    gap: 8,
    paddingHorizontal: 16,
    paddingBottom: 12,
  },
  filterChip: {
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.slate200,
    paddingHorizontal: 12,
    paddingVertical: 6,
    borderRadius: 999,
  },
  filterChipActive: {
    backgroundColor: colors.brandSoft,
    borderColor: colors.brand,
  },
  filterText: {
    fontSize: 12,
    fontWeight: '600',
    color: colors.slate700,
  },
  filterTextActive: {
    color: colors.brand,
    fontWeight: '700',
  },
  center: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  listContent: {
    paddingHorizontal: 16,
    paddingBottom: 24,
    gap: 10,
  },
  card: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: 12,
    backgroundColor: colors.surface,
    borderRadius: 16,
    padding: 14,
    borderWidth: 1,
    borderColor: colors.slate200,
  },
  cardUnread: {
    backgroundColor: '#F8FAFF',
    borderColor: '#BFDBFE',
  },
  iconBox: {
    width: 36,
    height: 36,
    borderRadius: 11,
    alignItems: 'center',
    justifyContent: 'center',
  },
  cardBody: {
    flex: 1,
    gap: 4,
  },
  cardTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  cardTitle: {
    flex: 1,
    fontSize: 14,
    fontWeight: '600',
    color: colors.slate900,
  },
  cardTitleUnread: {
    fontWeight: '800',
  },
  cardTime: {
    fontSize: 11,
    color: colors.slate400,
  },
  cardMessage: {
    fontSize: 13,
    color: colors.slate500,
    lineHeight: 18,
  },
  openLeadRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 3,
    marginTop: 4,
  },
  openLeadText: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.brand,
  },
  unreadDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
    backgroundColor: colors.brand,
    marginTop: 4,
  },
  pressed: {
    opacity: 0.78,
  },
  emptyBox: {
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 56,
    paddingHorizontal: 24,
    gap: 8,
  },
  emptyTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: colors.slate700,
    textAlign: 'center',
  },
  emptySub: {
    fontSize: 13,
    color: colors.slate400,
    textAlign: 'center',
    lineHeight: 19,
  },
});
