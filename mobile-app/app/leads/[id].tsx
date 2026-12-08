import React, { useState } from 'react';
import {
  ActivityIndicator,
  Linking,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '../../src/api/client';
import { useAuth } from '../../src/auth/AuthContext';
import { AssignBrokerModal } from '../../src/components/AssignBrokerModal';
import { DuplicateBanner } from '../../src/components/DuplicateBanner';
import { MoveStageModal } from '../../src/components/MoveStageModal';
import { NoteModal } from '../../src/components/NoteModal';
import { SlaBadge } from '../../src/components/SlaBadge';
import {
  formatRelativeTime,
  getStageConfig,
  SOURCE_LABELS,
} from '../../src/constants/leadStages';
import { colors } from '../../src/theme/colors';
import {
  DuplicateResolution,
  InteractionItem,
  InteractionType,
  LeadDetail,
  LeadStatus,
  PageResponse,
  UserResponse,
} from '../../src/types/api';

const INTERACTION_META: Record<
  InteractionType,
  { icon: keyof typeof Ionicons.glyphMap; color: string; bg: string; label: string }
> = {
  CREATED: { icon: 'sparkles-outline', color: colors.brand, bg: colors.brandSoft, label: 'Lead criado' },
  ASSIGNED: { icon: 'person-add-outline', color: colors.brand, bg: colors.brandSoft, label: 'Atribuído' },
  REASSIGNED: { icon: 'swap-horizontal-outline', color: colors.warning, bg: colors.warningSoft, label: 'Reatribuído' },
  STATUS_CHANGE: { icon: 'flag-outline', color: '#7C3AED', bg: '#F3E8FF', label: 'Mudança de etapa' },
  CALL: { icon: 'call-outline', color: colors.brand, bg: colors.brandSoft, label: 'Ligação' },
  WHATSAPP_OUT: { icon: 'logo-whatsapp', color: colors.success, bg: colors.successSoft, label: 'WhatsApp enviado' },
  WHATSAPP_IN: { icon: 'logo-whatsapp', color: '#0284C7', bg: '#E0F2FE', label: 'WhatsApp recebido' },
  NOTE: { icon: 'document-text-outline', color: colors.slate700, bg: colors.slate100, label: 'Nota' },
  SLA_BREACH: { icon: 'alert-circle-outline', color: colors.danger, bg: colors.dangerSoft, label: 'SLA estourado' },
  DUPLICATE_FLAGGED: { icon: 'warning-outline', color: colors.warning, bg: colors.warningSoft, label: 'Duplicidade detectada' },
  DUPLICATE_RESOLVED: { icon: 'checkmark-circle-outline', color: colors.success, bg: colors.successSoft, label: 'Duplicidade resolvida' },
  UPDATED: { icon: 'create-outline', color: colors.slate500, bg: colors.slate100, label: 'Atualizado' },
};

function formatCurrency(value: number | null): string | null {
  if (value === null || value === undefined) return null;
  try {
    return new Intl.NumberFormat('pt-BR', {
      style: 'currency',
      currency: 'BRL',
      maximumFractionDigits: 0,
    }).format(value);
  } catch {
    return `R$ ${value}`;
  }
}

export default function LeadDetailScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const leadId = Number(id);
  const router = useRouter();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';

  const [moveModalOpen, setMoveModalOpen] = useState(false);
  const [noteModalOpen, setNoteModalOpen] = useState(false);
  const [assignModalOpen, setAssignModalOpen] = useState(false);
  const [resolvingMatchId, setResolvingMatchId] = useState<number | null>(null);
  const [feedbackBanner, setFeedbackBanner] = useState<string | null>(null);

  const detailQuery = useQuery({
    queryKey: ['mobile-lead-detail', leadId],
    enabled: Number.isFinite(leadId) && leadId > 0,
    queryFn: () => apiRequest<LeadDetail>(`/api/leads/${leadId}`),
  });

  const interactionsQuery = useQuery({
    queryKey: ['mobile-lead-interactions', leadId],
    enabled: Number.isFinite(leadId) && leadId > 0,
    queryFn: () => apiRequest<PageResponse<InteractionItem>>(`/api/leads/${leadId}/interactions?size=40`),
  });

  const brokersQuery = useQuery({
    queryKey: ['mobile-brokers'],
    enabled: isManagerOrAdmin && assignModalOpen,
    queryFn: () => apiRequest<UserResponse[]>('/api/users?active=true'),
  });

  const invalidateAll = () => {
    void queryClient.invalidateQueries({ queryKey: ['mobile-lead-detail', leadId] });
    void queryClient.invalidateQueries({ queryKey: ['mobile-lead-interactions', leadId] });
    void queryClient.invalidateQueries({ queryKey: ['mobile-leads'] });
  };

  const showToast = (msg: string) => {
    setFeedbackBanner(msg);
    setTimeout(() => setFeedbackBanner((prev) => (prev === msg ? null : prev)), 3500);
  };

  const statusMutation = useMutation({
    mutationFn: (status: LeadStatus) =>
      apiRequest<LeadDetail>(`/api/leads/${leadId}/status`, {
        method: 'PATCH',
        body: { status },
      }),
    onSuccess: () => {
      setMoveModalOpen(false);
      invalidateAll();
      showToast('Etapa atualizada.');
    },
  });

  const interactionMutation = useMutation({
    mutationFn: (payload: { type: 'CALL' | 'WHATSAPP_OUT' | 'NOTE'; description: string }) =>
      apiRequest<InteractionItem>(`/api/leads/${leadId}/interactions`, {
        method: 'POST',
        body: payload,
      }),
    onSuccess: (_data, vars) => {
      setNoteModalOpen(false);
      invalidateAll();
      if (vars.type === 'NOTE') {
        showToast('Nota registrada na timeline.');
      } else {
        showToast('Contato registrado e SLA atualizado.');
      }
    },
  });

  const resolveDuplicateMutation = useMutation({
    mutationFn: ({
      matchId,
      resolution,
    }: {
      matchId: number;
      resolution: Exclude<DuplicateResolution, 'PENDING'>;
    }) => {
      setResolvingMatchId(matchId);
      return apiRequest<LeadDetail>(`/api/leads/${leadId}/duplicates/${matchId}`, {
        method: 'PATCH',
        body: { resolution },
      });
    },
    onSuccess: () => {
      setResolvingMatchId(null);
      invalidateAll();
      showToast('Duplicidade classificada.');
    },
    onError: () => {
      setResolvingMatchId(null);
    },
  });

  const assignMutation = useMutation({
    mutationFn: (brokerId: number) =>
      apiRequest<LeadDetail>(`/api/leads/${leadId}/assign`, {
        method: 'PATCH',
        body: { brokerId },
      }),
    onSuccess: () => {
      setAssignModalOpen(false);
      invalidateAll();
      showToast('Lead atribuído com sucesso.');
    },
  });

  const autoRouteMutation = useMutation({
    mutationFn: () =>
      apiRequest<LeadDetail>(`/api/leads/${leadId}/route`, {
        method: 'POST',
      }),
    onSuccess: () => {
      setAssignModalOpen(false);
      invalidateAll();
      showToast('Roteamento automático executado.');
    },
  });

  const lead = detailQuery.data?.lead;
  const duplicateAlert = detailQuery.data?.duplicateAlert;
  const interactions = interactionsQuery.data?.content ?? [];

  const handleWhatsApp = async () => {
    if (!lead) return;
    const digits = lead.phoneE164.replace(/\D/g, '');
    const firstName = lead.fullName.trim().split(/\s+/)[0] || lead.fullName;
    const brokerName = user?.fullName?.split(/\s+/)[0] ?? 'equipe';
    const message = encodeURIComponent(
      `Olá ${firstName}, tudo bem? Aqui é ${brokerName} da imobiliária. Vi seu interesse e estou à disposição para te ajudar!`
    );
    const url = `https://wa.me/${digits}?text=${message}`;

    interactionMutation.mutate({
      type: 'WHATSAPP_OUT',
      description: `Contato iniciado via WhatsApp no app mobile (${lead.phoneE164})`,
    });

    try {
      await Linking.openURL(url);
    } catch {
      showToast('Contato registrado no CRM (WhatsApp não disponível neste dispositivo).');
    }
  };

  const handleCall = async () => {
    if (!lead) return;
    const url = `tel:${lead.phoneE164}`;

    interactionMutation.mutate({
      type: 'CALL',
      description: `Ligação iniciada pelo app mobile (${lead.phoneE164})`,
    });

    try {
      await Linking.openURL(url);
    } catch {
      showToast('Ligação registrada no CRM (discador não disponível neste dispositivo).');
    }
  };

  const stage = lead ? getStageConfig(lead.status) : null;
  const budgetText =
    lead && (lead.budgetMin !== null || lead.budgetMax !== null)
      ? [formatCurrency(lead.budgetMin), formatCurrency(lead.budgetMax)].filter(Boolean).join(' – ')
      : null;

  return (
    <SafeAreaView style={styles.safe} edges={['top', 'bottom']}>
      {/* Top Bar */}
      <View style={styles.header}>
        <Pressable onPress={() => router.back()} style={styles.backBtn} hitSlop={10}>
          <Ionicons name="chevron-back" size={24} color={colors.slate900} />
          <Text style={styles.backText}>Leads</Text>
        </Pressable>

        {stage && lead ? (
          <Pressable
            onPress={() => setMoveModalOpen(true)}
            style={[styles.stagePill, { backgroundColor: stage.bg }]}
          >
            <View style={[styles.stageDot, { backgroundColor: stage.color }]} />
            <Text style={[styles.stagePillText, { color: stage.color }]}>{stage.label}</Text>
            <Ionicons name="chevron-down" size={14} color={stage.color} />
          </Pressable>
        ) : null}
      </View>

      {feedbackBanner ? (
        <View style={styles.toast}>
          <Ionicons name="checkmark-circle" size={16} color="#FFFFFF" />
          <Text style={styles.toastText}>{feedbackBanner}</Text>
        </View>
      ) : null}

      {detailQuery.isLoading ? (
        <View style={styles.center}>
          <ActivityIndicator size="large" color={colors.brand} />
        </View>
      ) : !lead ? (
        <View style={styles.center}>
          <Text style={styles.errorText}>Lead não encontrado.</Text>
        </View>
      ) : (
        <>
          <ScrollView
            contentContainerStyle={styles.scrollContent}
            showsVerticalScrollIndicator={false}
            refreshControl={
              <RefreshControl
                refreshing={detailQuery.isRefetching || interactionsQuery.isRefetching}
                onRefresh={() => {
                  void detailQuery.refetch();
                  void interactionsQuery.refetch();
                }}
                tintColor={colors.brand}
              />
            }
          >
            {/* Main Info Card */}
            <View style={styles.card}>
              <Text style={styles.leadName}>{lead.fullName}</Text>

              <View style={styles.inlineBadges}>
                <SlaBadge lead={lead} />
                {lead.firstContactAt ? (
                  <View style={styles.contactedBadge}>
                    <Ionicons name="checkmark-done" size={13} color={colors.success} />
                    <Text style={styles.contactedText}>
                      1º contato {formatRelativeTime(lead.firstContactAt)}
                    </Text>
                  </View>
                ) : null}
                <View style={styles.sourceBadge}>
                  <Text style={styles.sourceText}>{SOURCE_LABELS[lead.source] ?? lead.source}</Text>
                </View>
              </View>

              <View style={styles.infoList}>
                <View style={styles.infoRow}>
                  <Ionicons name="call-outline" size={16} color={colors.slate500} />
                  <Text style={styles.infoValue}>{lead.phoneE164}</Text>
                </View>

                {lead.email ? (
                  <View style={styles.infoRow}>
                    <Ionicons name="mail-outline" size={16} color={colors.slate500} />
                    <Text style={styles.infoValue}>{lead.email}</Text>
                  </View>
                ) : null}

                {lead.propertyInterestType || lead.targetRegion ? (
                  <View style={styles.infoRow}>
                    <Ionicons name="home-outline" size={16} color={colors.slate500} />
                    <Text style={styles.infoValue}>
                      {[lead.propertyInterestType, lead.targetRegion].filter(Boolean).join(' • ')}
                    </Text>
                  </View>
                ) : null}

                {budgetText ? (
                  <View style={styles.infoRow}>
                    <Ionicons name="cash-outline" size={16} color={colors.slate500} />
                    <Text style={styles.infoValue}>{budgetText}</Text>
                  </View>
                ) : null}

                <View style={styles.infoRow}>
                  <Ionicons name="person-outline" size={16} color={colors.slate500} />
                  <Text style={styles.infoValue}>
                    {lead.assignedBroker ? lead.assignedBroker.fullName : 'Aguardando na fila'}
                  </Text>
                  {isManagerOrAdmin ? (
                    <Pressable
                      onPress={() => setAssignModalOpen(true)}
                      style={styles.changeBrokerBtn}
                    >
                      <Text style={styles.changeBrokerText}>Alterar</Text>
                    </Pressable>
                  ) : null}
                </View>
              </View>
            </View>

            {/* Duplicate Alert Banner */}
            {duplicateAlert && duplicateAlert.matches.length > 0 ? (
              <DuplicateBanner
                alert={duplicateAlert}
                resolvingMatchId={resolvingMatchId}
                onResolve={(matchId, resolution) =>
                  resolveDuplicateMutation.mutate({ matchId, resolution })
                }
                onOpenRelatedLead={(relatedId) => router.push(`/leads/${relatedId}`)}
              />
            ) : null}

            {/* Timeline */}
            <View style={styles.timelineSection}>
              <Text style={styles.sectionTitle}>Timeline ({interactions.length})</Text>

              {interactionsQuery.isLoading ? (
                <ActivityIndicator color={colors.brand} style={{ marginTop: 12 }} />
              ) : interactions.length === 0 ? (
                <Text style={styles.emptyTimeline}>Nenhuma interação registrada ainda.</Text>
              ) : (
                <View style={styles.timelineList}>
                  {interactions.map((item) => {
                    const meta = INTERACTION_META[item.type] ?? INTERACTION_META.NOTE;
                    return (
                      <View key={item.id} style={styles.timelineItem}>
                        <View style={[styles.timelineIcon, { backgroundColor: meta.bg }]}>
                          <Ionicons name={meta.icon} size={15} color={meta.color} />
                        </View>
                        <View style={styles.timelineBody}>
                          <View style={styles.timelineTop}>
                            <Text style={styles.timelineLabel}>{meta.label}</Text>
                            <Text style={styles.timelineTime}>
                              {formatRelativeTime(item.createdAt)}
                            </Text>
                          </View>
                          <Text style={styles.timelineDesc}>{item.description}</Text>
                          {item.actor ? (
                            <Text style={styles.timelineActor}>por {item.actor.fullName}</Text>
                          ) : null}
                        </View>
                      </View>
                    );
                  })}
                </View>
              )}
            </View>
          </ScrollView>

          {/* Sticky Thumb-Friendly Quick Action Bar */}
          <View style={styles.actionBar}>
            <Pressable
              onPress={() => void handleWhatsApp()}
              style={({ pressed }) => [styles.actionBtn, styles.waBtn, pressed && styles.pressed]}
            >
              <Ionicons name="logo-whatsapp" size={19} color="#FFFFFF" />
              <Text style={styles.actionBtnText}>WhatsApp</Text>
            </Pressable>

            <Pressable
              onPress={() => void handleCall()}
              style={({ pressed }) => [styles.actionBtn, styles.callBtn, pressed && styles.pressed]}
            >
              <Ionicons name="call" size={18} color="#FFFFFF" />
              <Text style={styles.actionBtnText}>Ligar</Text>
            </Pressable>

            <Pressable
              onPress={() => setNoteModalOpen(true)}
              style={({ pressed }) => [styles.actionBtn, styles.noteBtn, pressed && styles.pressed]}
            >
              <Ionicons name="document-text-outline" size={18} color={colors.slate700} />
              <Text style={styles.noteBtnText}>Nota</Text>
            </Pressable>
          </View>

          {/* Modals */}
          <MoveStageModal
            lead={moveModalOpen ? lead : null}
            submitting={statusMutation.isPending}
            onClose={() => setMoveModalOpen(false)}
            onSelectStage={(nextStatus) => statusMutation.mutate(nextStatus)}
          />

          <NoteModal
            visible={noteModalOpen}
            submitting={interactionMutation.isPending}
            onClose={() => setNoteModalOpen(false)}
            onSubmit={(description) =>
              interactionMutation.mutate({ type: 'NOTE', description })
            }
          />

          <AssignBrokerModal
            visible={assignModalOpen}
            brokers={brokersQuery.data ?? []}
            currentBrokerId={lead.assignedBroker?.id ?? null}
            submitting={assignMutation.isPending || autoRouteMutation.isPending}
            onClose={() => setAssignModalOpen(false)}
            onAssign={(brokerId) => assignMutation.mutate(brokerId)}
            onAutoRoute={() => autoRouteMutation.mutate()}
          />
        </>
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
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: colors.surface,
    borderBottomWidth: 1,
    borderBottomColor: colors.slate200,
  },
  backBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 2,
  },
  backText: {
    fontSize: 16,
    fontWeight: '600',
    color: colors.slate900,
  },
  stagePill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 999,
  },
  stageDot: {
    width: 7,
    height: 7,
    borderRadius: 3.5,
  },
  stagePillText: {
    fontSize: 12,
    fontWeight: '700',
  },
  toast: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    backgroundColor: colors.slate900,
    paddingHorizontal: 16,
    paddingVertical: 10,
  },
  toastText: {
    color: '#FFFFFF',
    fontSize: 13,
    fontWeight: '600',
  },
  center: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  errorText: {
    fontSize: 15,
    color: colors.slate500,
  },
  scrollContent: {
    padding: 16,
    paddingBottom: 24,
    gap: 14,
  },
  card: {
    backgroundColor: colors.surface,
    borderRadius: 18,
    padding: 16,
    borderWidth: 1,
    borderColor: colors.slate200,
    gap: 12,
  },
  leadName: {
    fontSize: 22,
    fontWeight: '800',
    color: colors.slate900,
  },
  inlineBadges: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  contactedBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    backgroundColor: colors.successSoft,
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 999,
  },
  contactedText: {
    fontSize: 11,
    fontWeight: '700',
    color: '#15803D',
  },
  sourceBadge: {
    backgroundColor: colors.slate100,
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 999,
  },
  sourceText: {
    fontSize: 11,
    fontWeight: '600',
    color: colors.slate700,
  },
  infoList: {
    gap: 9,
    paddingTop: 4,
    borderTopWidth: 1,
    borderTopColor: colors.slate100,
  },
  infoRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  infoValue: {
    flex: 1,
    fontSize: 14,
    color: colors.slate700,
    fontWeight: '500',
  },
  changeBrokerBtn: {
    backgroundColor: colors.brandSoft,
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 8,
  },
  changeBrokerText: {
    fontSize: 12,
    fontWeight: '700',
    color: colors.brand,
  },
  timelineSection: {
    gap: 10,
  },
  sectionTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.slate900,
  },
  emptyTimeline: {
    fontSize: 13,
    color: colors.slate400,
  },
  timelineList: {
    gap: 10,
  },
  timelineItem: {
    flexDirection: 'row',
    gap: 10,
    backgroundColor: colors.surface,
    borderRadius: 14,
    padding: 12,
    borderWidth: 1,
    borderColor: colors.slate200,
  },
  timelineIcon: {
    width: 32,
    height: 32,
    borderRadius: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  timelineBody: {
    flex: 1,
    gap: 3,
  },
  timelineTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  timelineLabel: {
    fontSize: 13,
    fontWeight: '700',
    color: colors.slate900,
  },
  timelineTime: {
    fontSize: 11,
    color: colors.slate400,
  },
  timelineDesc: {
    fontSize: 13,
    color: colors.slate700,
    lineHeight: 18,
  },
  timelineActor: {
    fontSize: 11,
    color: colors.slate400,
    marginTop: 2,
  },
  actionBar: {
    flexDirection: 'row',
    gap: 8,
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: colors.surface,
    borderTopWidth: 1,
    borderTopColor: colors.slate200,
  },
  actionBtn: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 6,
    paddingVertical: 12,
    borderRadius: 12,
  },
  waBtn: {
    backgroundColor: colors.success,
    flex: 1.25,
  },
  callBtn: {
    backgroundColor: colors.brand,
  },
  noteBtn: {
    backgroundColor: colors.slate100,
    flex: 0.85,
  },
  actionBtnText: {
    color: '#FFFFFF',
    fontSize: 14,
    fontWeight: '700',
  },
  noteBtnText: {
    color: colors.slate700,
    fontSize: 14,
    fontWeight: '700',
  },
  pressed: {
    opacity: 0.78,
  },
});
