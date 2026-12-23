import React, { useState } from 'react';
import {
  ActivityIndicator,
  Platform,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useQuery } from '@tanstack/react-query';
import { apiRequest } from '../../src/api/client';
import { useAuth } from '../../src/auth/AuthContext';
import { AvailabilityToggle } from '../../src/components/AvailabilityToggle';
import { registerPushDeviceIfSupported } from '../../src/notifications/pushService';
import { colors } from '../../src/theme/colors';
import { DashboardOverview } from '../../src/types/api';

function getInitials(name?: string | null): string {
  if (!name) return 'BO';
  const parts = name.trim().split(/\s+/);
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export default function ProfileScreen() {
  const { user, apiBaseUrl, logout, refreshUser } = useAuth();
  const router = useRouter();
  const [pushMessage, setPushMessage] = useState<string | null>(null);
  const [registeringPush, setRegisteringPush] = useState(false);

  const overviewQuery = useQuery({
    queryKey: ['mobile-analytics-overview', user?.id],
    enabled: Boolean(user),
    queryFn: () => apiRequest<DashboardOverview>('/api/analytics/overview'),
  });

  const handleTestPush = async () => {
    setRegisteringPush(true);
    setPushMessage(null);
    const res = await registerPushDeviceIfSupported();
    setRegisteringPush(false);
    switch (res.status) {
      case 'registered':
        setPushMessage('Dispositivo registrado com sucesso para alertas Push!');
        break;
      case 'web_unsupported':
        setPushMessage('Push nativo APNs/FCM funciona no iPhone/Android (via Expo Go ou app instalado).');
        break;
      case 'simulator':
        setPushMessage('Use um iPhone/Android físico para gerar o token Push nativo.');
        break;
      case 'denied':
        setPushMessage('Permissão de notificações negada nas configurações do aparelho.');
        break;
      default:
        setPushMessage('Não foi possível registrar o dispositivo agora.');
        break;
    }
  };

  const overview = overviewQuery.data;
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  return (
    <SafeAreaView style={styles.safe} edges={['top']}>
      <ScrollView
        contentContainerStyle={styles.container}
        showsVerticalScrollIndicator={false}
        refreshControl={
          <RefreshControl
            refreshing={overviewQuery.isRefetching}
            onRefresh={() => {
              void refreshUser();
              void overviewQuery.refetch();
            }}
            tintColor={colors.brand}
          />
        }
      >
        <Text style={styles.title}>Perfil</Text>

        {/* User Card */}
        <View style={styles.card}>
          <View style={styles.userRow}>
            <View style={styles.avatar}>
              <Text style={styles.avatarText}>{getInitials(user?.fullName)}</Text>
            </View>
            <View style={styles.userInfo}>
              <Text style={styles.name}>{user?.fullName}</Text>
              <Text style={styles.email}>{user?.email}</Text>
              <View style={styles.roleRow}>
                <View style={styles.badge}>
                  <Text style={styles.badgeText}>{user?.role}</Text>
                </View>
                <AvailabilityToggle />
              </View>
            </View>
          </View>
          <Text style={styles.availHint}>
            Fora do horário global de distribuição, você só recebe novos leads da fila se estiver marcado como Online.
          </Text>
        </View>

        {/* KPIs Overview */}
        <View style={styles.section}>
          <Text style={styles.sectionTitle}>
            {isManagerOrAdmin ? 'Resumo Gerencial' : 'Meu Desempenho'}
          </Text>

          {overviewQuery.isLoading ? (
            <View style={styles.card}>
              <ActivityIndicator color={colors.brand} />
            </View>
          ) : overview ? (
            <>
              <View style={styles.kpiGrid}>
                <View style={styles.kpiTile}>
                  <Ionicons name="people-outline" size={18} color={colors.brand} />
                  <Text style={styles.kpiValue}>{overview.totalLeads}</Text>
                  <Text style={styles.kpiLabel}>Leads no funil</Text>
                </View>

                <View style={styles.kpiTile}>
                  <Ionicons name="trending-up-outline" size={18} color={colors.success} />
                  <Text style={styles.kpiValue}>
                    {overview.conversionRatePercent.toFixed(1)}%
                  </Text>
                  <Text style={styles.kpiLabel}>Conversão</Text>
                </View>

                <View style={styles.kpiTile}>
                  <Ionicons name="stopwatch-outline" size={18} color={colors.warning} />
                  <Text style={styles.kpiValue}>
                    {overview.averageFirstContactMinutes !== null
                      ? `${Math.round(overview.averageFirstContactMinutes)}m`
                      : '—'}
                  </Text>
                  <Text style={styles.kpiLabel}>1º contato médio</Text>
                </View>

                <View style={styles.kpiTile}>
                  <Ionicons name="trophy-outline" size={18} color="#7C3AED" />
                  <Text style={styles.kpiValue}>{overview.wonLeads}</Text>
                  <Text style={styles.kpiLabel}>Ganhos</Text>
                </View>
              </View>

              {(overview.unassignedLeads > 0 || overview.pendingDuplicateReviews > 0) ? (
                <View style={styles.attentionCard}>
                  <Ionicons name="information-circle-outline" size={18} color="#B45309" />
                  <Text style={styles.attentionText}>
                    {overview.unassignedLeads > 0
                      ? `${overview.unassignedLeads} lead(s) aguardando na fila. `
                      : ''}
                    {overview.pendingDuplicateReviews > 0
                      ? `${overview.pendingDuplicateReviews} alerta(s) de duplicidade pendente(s).`
                      : ''}
                  </Text>
                </View>
              ) : null}
            </>
          ) : null}
        </View>

        {/* Push & Connection Info */}
        <View style={styles.card}>
          <Text style={styles.cardSectionTitle}>Notificações & Conexão</Text>
          <View style={styles.metaRow}>
            <Text style={styles.metaLabel}>Plataforma</Text>
            <Text style={styles.metaValue}>{Platform.OS.toUpperCase()}</Text>
          </View>
          <View style={styles.metaRow}>
            <Text style={styles.metaLabel}>Servidor API</Text>
            <Text style={styles.metaValue} numberOfLines={1}>
              {apiBaseUrl || 'Proxy local (Docker)'}
            </Text>
          </View>

          <Pressable
            onPress={() => void handleTestPush()}
            disabled={registeringPush}
            style={({ pressed }) => [styles.pushBtn, pressed && styles.pressed]}
          >
            {registeringPush ? (
              <ActivityIndicator size="small" color={colors.brand} />
            ) : (
              <Ionicons name="notifications-outline" size={16} color={colors.brand} />
            )}
            <Text style={styles.pushBtnText}>Ativar / Atualizar Push neste aparelho</Text>
          </Pressable>

          {pushMessage ? <Text style={styles.pushHint}>{pushMessage}</Text> : null}
        </View>

        {/* Change Password & Logout */}
        <Pressable
          style={({ pressed }) => [styles.changePassBtn, pressed && styles.pressed]}
          onPress={() => router.push('/change-password')}
        >
          <Ionicons name="key-outline" size={18} color={colors.slate700} />
          <Text style={styles.changePassText}>Alterar minha senha</Text>
        </Pressable>

        <Pressable
          style={({ pressed }) => [styles.logoutButton, pressed && styles.pressed]}
          onPress={() => void logout()}
        >
          <Ionicons name="log-out-outline" size={18} color={colors.danger} />
          <Text style={styles.logoutText}>Sair da conta</Text>
        </Pressable>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
    backgroundColor: colors.background,
  },
  container: {
    padding: 18,
    paddingBottom: 32,
    gap: 16,
  },
  title: {
    fontSize: 24,
    fontWeight: '800',
    color: colors.slate900,
  },
  card: {
    backgroundColor: colors.surface,
    borderRadius: 18,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.slate200,
    gap: 12,
  },
  userRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 14,
  },
  avatar: {
    width: 54,
    height: 54,
    borderRadius: 27,
    backgroundColor: colors.brand,
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarText: {
    color: '#FFFFFF',
    fontSize: 18,
    fontWeight: '800',
  },
  userInfo: {
    flex: 1,
    gap: 3,
  },
  name: {
    fontSize: 17,
    fontWeight: '700',
    color: colors.slate900,
  },
  email: {
    fontSize: 13,
    color: colors.slate500,
  },
  roleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    marginTop: 4,
  },
  badge: {
    backgroundColor: colors.brandSoft,
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
  },
  badgeText: {
    fontSize: 11,
    fontWeight: '700',
    color: colors.brand,
  },
  availHint: {
    fontSize: 12,
    color: colors.slate500,
    lineHeight: 17,
    paddingTop: 8,
    borderTopWidth: 1,
    borderTopColor: colors.slate100,
  },
  section: {
    gap: 10,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.slate900,
  },
  kpiGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 10,
  },
  kpiTile: {
    width: '48%',
    backgroundColor: colors.surface,
    borderRadius: 16,
    padding: 14,
    borderWidth: 1,
    borderColor: colors.slate200,
    gap: 5,
  },
  kpiValue: {
    fontSize: 22,
    fontWeight: '800',
    color: colors.slate900,
  },
  kpiLabel: {
    fontSize: 12,
    color: colors.slate500,
    fontWeight: '500',
  },
  attentionCard: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    backgroundColor: colors.warningSoft,
    borderRadius: 12,
    padding: 12,
  },
  attentionText: {
    flex: 1,
    fontSize: 12,
    fontWeight: '600',
    color: '#92400E',
    lineHeight: 17,
  },
  cardSectionTitle: {
    fontSize: 14,
    fontWeight: '700',
    color: colors.slate900,
  },
  metaRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 12,
  },
  metaLabel: {
    fontSize: 13,
    color: colors.slate500,
  },
  metaValue: {
    fontSize: 13,
    fontWeight: '600',
    color: colors.slate900,
    flexShrink: 1,
  },
  pushBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    backgroundColor: colors.brandSoft,
    paddingVertical: 11,
    borderRadius: 12,
    marginTop: 4,
  },
  pushBtnText: {
    fontSize: 13,
    fontWeight: '700',
    color: colors.brand,
  },
  pushHint: {
    fontSize: 12,
    color: colors.slate500,
    lineHeight: 17,
  },
  changePassBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.slate200,
    paddingVertical: 14,
    borderRadius: 14,
  },
  changePassText: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.slate700,
  },
  logoutButton: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    backgroundColor: colors.dangerSoft,
    paddingVertical: 14,
    borderRadius: 14,
  },
  logoutText: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.danger,
  },
  pressed: {
    opacity: 0.78,
  },
});
