import React, { useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  NativeScrollEvent,
  NativeSyntheticEvent,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  useWindowDimensions,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useRouter } from 'expo-router';
import { Ionicons } from '@expo/vector-icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '../../src/api/client';
import { useAuth } from '../../src/auth/AuthContext';
import { AvailabilityToggle } from '../../src/components/AvailabilityToggle';
import { CreateLeadModal } from '../../src/components/CreateLeadModal';
import { LeadCard } from '../../src/components/LeadCard';
import { MoveStageModal } from '../../src/components/MoveStageModal';
import { ALL_STAGES, KANBAN_STAGES } from '../../src/constants/leadStages';
import { colors } from '../../src/theme/colors';
import {
  CreateLeadPayload,
  LeadDetail,
  LeadStatus,
  LeadSummary,
  PageResponse,
} from '../../src/types/api';

type ViewMode = 'KANBAN' | 'LIST';
type ScopeMode = 'MINE' | 'ALL';

const COLUMN_GAP = 12;

export default function LeadsScreen() {
  const { user } = useAuth();
  const router = useRouter();
  const queryClient = useQueryClient();
  const { width: screenWidth } = useWindowDimensions();

  const isManagerOrAdmin = user?.role === 'ADMIN' || user?.role === 'MANAGER';
  const [viewMode, setViewMode] = useState<ViewMode>('KANBAN');
  const [scope, setScope] = useState<ScopeMode>(isManagerOrAdmin ? 'ALL' : 'MINE');
  const [activeStageIdx, setActiveStageIdx] = useState(0);
  const [searchText, setSearchText] = useState('');
  const [listStatusFilter, setListStatusFilter] = useState<LeadStatus | 'ALL'>('ALL');
  const [movingLead, setMovingLead] = useState<LeadSummary | null>(null);
  const [createModalOpen, setCreateModalOpen] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  const kanbanScrollRef = useRef<ScrollView | null>(null);
  const columnWidth = Math.max(260, Math.min(screenWidth - 44, 340));
  const snapInterval = columnWidth + COLUMN_GAP;

  const leadsQuery = useQuery({
    queryKey: ['mobile-leads', scope, user?.id],
    enabled: Boolean(user),
    queryFn: async () => {
      const params = new URLSearchParams({ size: '100', sort: 'createdAt,desc' });
      if (scope === 'MINE' && user?.id) {
        params.set('assignedBrokerId', String(user.id));
      }
      return apiRequest<PageResponse<LeadSummary>>(`/api/leads?${params.toString()}`);
    },
  });

  const changeStatusMutation = useMutation({
    mutationFn: ({ id, status }: { id: number; status: LeadStatus }) =>
      apiRequest<LeadDetail>(`/api/leads/${id}/status`, {
        method: 'PATCH',
        body: { status },
      }),
    onSuccess: () => {
      setMovingLead(null);
      void queryClient.invalidateQueries({ queryKey: ['mobile-leads'] });
    },
  });

  const createLeadMutation = useMutation({
    mutationFn: (payload: CreateLeadPayload) =>
      apiRequest<LeadDetail>('/api/leads', {
        method: 'POST',
        body: payload,
      }),
    onSuccess: () => {
      setCreateError(null);
      setCreateModalOpen(false);
      void queryClient.invalidateQueries({ queryKey: ['mobile-leads'] });
    },
    onError: (err) => {
      setCreateError(err instanceof Error ? err.message : 'Erro ao cadastrar lead.');
    },
  });

  const leads = leadsQuery.data?.content ?? [];

  const groupedByStage = useMemo(() => {
    const map: Record<LeadStatus, LeadSummary[]> = {
      NEW: [],
      CONTACTED: [],
      QUALIFIED: [],
      VISIT_SCHEDULED: [],
      NEGOTIATION: [],
      WON: [],
      LOST: [],
      DORMANT: [],
    };
    for (const lead of leads) {
      map[lead.status]?.push(lead);
    }
    return map;
  }, [leads]);

  const filteredListLeads = useMemo(() => {
    const q = searchText.trim().toLowerCase();
    return leads.filter((lead) => {
      if (listStatusFilter !== 'ALL' && lead.status !== listStatusFilter) {
        return false;
      }
      if (!q) return true;
      return (
        lead.fullName.toLowerCase().includes(q) ||
        lead.phoneE164.toLowerCase().includes(q) ||
        (lead.targetRegion?.toLowerCase().includes(q) ?? false)
      );
    });
  }, [leads, searchText, listStatusFilter]);

  const jumpToStage = (index: number) => {
    setActiveStageIdx(index);
    kanbanScrollRef.current?.scrollTo({
      x: index * snapInterval,
      animated: true,
    });
  };

  const handleKanbanScrollEnd = (e: NativeSyntheticEvent<NativeScrollEvent>) => {
    const x = e.nativeEvent.contentOffset.x;
    const idx = Math.round(x / snapInterval);
    if (idx >= 0 && idx < KANBAN_STAGES.length) {
      setActiveStageIdx(idx);
    }
  };

  return (
    <SafeAreaView style={styles.safe} edges={['top']}>
      {/* Header */}
      <View style={styles.header}>
        <View style={styles.headerLeft}>
          <Text style={styles.eyebrow}>BringOver CRM</Text>
          <Text style={styles.title}>
            {scope === 'MINE' ? 'Meus Leads' : 'Leads da Equipe'}
          </Text>
        </View>
        <AvailabilityToggle />
      </View>

      {/* View & Scope Switcher */}
      <View style={styles.toolbar}>
        <View style={styles.segmented}>
          <Pressable
            onPress={() => setViewMode('KANBAN')}
            style={[styles.segBtn, viewMode === 'KANBAN' && styles.segBtnActive]}
          >
            <Ionicons
              name="albums-outline"
              size={14}
              color={viewMode === 'KANBAN' ? colors.brand : colors.slate500}
            />
            <Text style={[styles.segText, viewMode === 'KANBAN' && styles.segTextActive]}>
              Kanban
            </Text>
          </Pressable>
          <Pressable
            onPress={() => setViewMode('LIST')}
            style={[styles.segBtn, viewMode === 'LIST' && styles.segBtnActive]}
          >
            <Ionicons
              name="list-outline"
              size={14}
              color={viewMode === 'LIST' ? colors.brand : colors.slate500}
            />
            <Text style={[styles.segText, viewMode === 'LIST' && styles.segTextActive]}>
              Lista
            </Text>
          </Pressable>
        </View>

        {isManagerOrAdmin ? (
          <View style={styles.segmented}>
            <Pressable
              onPress={() => setScope('MINE')}
              style={[styles.segBtn, scope === 'MINE' && styles.segBtnActive]}
            >
              <Text style={[styles.segText, scope === 'MINE' && styles.segTextActive]}>
                Meus
              </Text>
            </Pressable>
            <Pressable
              onPress={() => setScope('ALL')}
              style={[styles.segBtn, scope === 'ALL' && styles.segBtnActive]}
            >
              <Text style={[styles.segText, scope === 'ALL' && styles.segTextActive]}>
                Todos
              </Text>
            </Pressable>
          </View>
        ) : (
          <Text style={styles.countText}>{leads.length} leads</Text>
        )}
      </View>

      {leadsQuery.isLoading ? (
        <View style={styles.center}>
          <ActivityIndicator size="large" color={colors.brand} />
          <Text style={styles.loadingText}>Carregando leads...</Text>
        </View>
      ) : leadsQuery.isError ? (
        <View style={styles.center}>
          <Ionicons name="cloud-offline-outline" size={36} color={colors.slate400} />
          <Text style={styles.errorTitle}>Não foi possível carregar os leads</Text>
          <Pressable style={styles.retryBtn} onPress={() => void leadsQuery.refetch()}>
            <Text style={styles.retryText}>Tentar novamente</Text>
          </Pressable>
        </View>
      ) : viewMode === 'KANBAN' ? (
        <View style={styles.flex}>
          {/* Quick Stage Pill Bar */}
          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.stagePillsContainer}
            style={styles.stagePillsBar}
          >
            {KANBAN_STAGES.map((stage, idx) => {
              const count = groupedByStage[stage.key].length;
              const isActive = idx === activeStageIdx;
              return (
                <Pressable
                  key={stage.key}
                  onPress={() => jumpToStage(idx)}
                  style={[
                    styles.stagePill,
                    isActive && { backgroundColor: stage.bg, borderColor: stage.color },
                  ]}
                >
                  <View style={[styles.stagePillDot, { backgroundColor: stage.color }]} />
                  <Text
                    style={[
                      styles.stagePillText,
                      isActive && { color: stage.color, fontWeight: '700' },
                    ]}
                  >
                    {stage.shortLabel}
                  </Text>
                  <View
                    style={[
                      styles.stagePillCount,
                      isActive && { backgroundColor: stage.color },
                    ]}
                  >
                    <Text
                      style={[
                        styles.stagePillCountText,
                        isActive && { color: '#FFFFFF' },
                      ]}
                    >
                      {count}
                    </Text>
                  </View>
                </Pressable>
              );
            })}
          </ScrollView>

          {/* Horizontal Compact Kanban Columns */}
          <ScrollView
            ref={kanbanScrollRef}
            horizontal
            showsHorizontalScrollIndicator={false}
            decelerationRate="fast"
            snapToInterval={snapInterval}
            snapToAlignment="start"
            onMomentumScrollEnd={handleKanbanScrollEnd}
            contentContainerStyle={styles.kanbanContainer}
          >
            {KANBAN_STAGES.map((stage) => {
              const items = groupedByStage[stage.key];
              return (
                <View key={stage.key} style={[styles.column, { width: columnWidth }]}>
                  <View style={[styles.columnHeader, { borderLeftColor: stage.color }]}>
                    <Text style={styles.columnTitle}>{stage.label}</Text>
                    <View style={[styles.columnBadge, { backgroundColor: stage.bg }]}>
                      <Text style={[styles.columnBadgeText, { color: stage.color }]}>
                        {items.length}
                      </Text>
                    </View>
                  </View>

                  <ScrollView
                    showsVerticalScrollIndicator={false}
                    contentContainerStyle={styles.columnContent}
                    refreshControl={
                      <RefreshControl
                        refreshing={leadsQuery.isRefetching}
                        onRefresh={() => void leadsQuery.refetch()}
                        tintColor={colors.brand}
                      />
                    }
                  >
                    {items.length === 0 ? (
                      <View style={styles.emptyCol}>
                        <Ionicons name="folder-open-outline" size={24} color={colors.slate400} />
                        <Text style={styles.emptyColText}>Nenhum lead nesta etapa</Text>
                      </View>
                    ) : (
                      items.map((lead) => (
                        <LeadCard
                          key={lead.id}
                          lead={lead}
                          showBroker={scope === 'ALL'}
                          onPress={() => router.push(`/leads/${lead.id}`)}
                          onMoveStage={() => setMovingLead(lead)}
                        />
                      ))
                    )}
                  </ScrollView>
                </View>
              );
            })}
          </ScrollView>
        </View>
      ) : (
        /* List Mode */
        <View style={styles.flex}>
          <View style={styles.searchWrap}>
            <Ionicons name="search-outline" size={18} color={colors.slate400} />
            <TextInput
              style={styles.searchInput}
              value={searchText}
              onChangeText={setSearchText}
              placeholder="Buscar por nome, telefone ou região..."
              placeholderTextColor={colors.slate400}
            />
            {searchText ? (
              <Pressable onPress={() => setSearchText('')} hitSlop={8}>
                <Ionicons name="close-circle" size={18} color={colors.slate400} />
              </Pressable>
            ) : null}
          </View>

          <ScrollView
            horizontal
            showsHorizontalScrollIndicator={false}
            contentContainerStyle={styles.stagePillsContainer}
            style={styles.stagePillsBar}
          >
            <Pressable
              onPress={() => setListStatusFilter('ALL')}
              style={[
                styles.stagePill,
                listStatusFilter === 'ALL' && {
                  backgroundColor: colors.brandSoft,
                  borderColor: colors.brand,
                },
              ]}
            >
              <Text
                style={[
                  styles.stagePillText,
                  listStatusFilter === 'ALL' && { color: colors.brand, fontWeight: '700' },
                ]}
              >
                Todos ({leads.length})
              </Text>
            </Pressable>
            {ALL_STAGES.map((stage) => {
              const isActive = listStatusFilter === stage.key;
              return (
                <Pressable
                  key={stage.key}
                  onPress={() => setListStatusFilter(stage.key)}
                  style={[
                    styles.stagePill,
                    isActive && { backgroundColor: stage.bg, borderColor: stage.color },
                  ]}
                >
                  <View style={[styles.stagePillDot, { backgroundColor: stage.color }]} />
                  <Text
                    style={[
                      styles.stagePillText,
                      isActive && { color: stage.color, fontWeight: '700' },
                    ]}
                  >
                    {stage.shortLabel} ({groupedByStage[stage.key].length})
                  </Text>
                </Pressable>
              );
            })}
          </ScrollView>

          <FlatList
            data={filteredListLeads}
            keyExtractor={(item) => String(item.id)}
            contentContainerStyle={styles.listContent}
            refreshControl={
              <RefreshControl
                refreshing={leadsQuery.isRefetching}
                onRefresh={() => void leadsQuery.refetch()}
                tintColor={colors.brand}
              />
            }
            ListEmptyComponent={
              <View style={styles.emptyCol}>
                <Ionicons name="search-outline" size={28} color={colors.slate400} />
                <Text style={styles.emptyColText}>Nenhum lead encontrado</Text>
              </View>
            }
            renderItem={({ item }) => (
              <LeadCard
                lead={item}
                showStageChip
                showBroker={scope === 'ALL'}
                onPress={() => router.push(`/leads/${item.id}`)}
                onMoveStage={() => setMovingLead(item)}
              />
            )}
          />
        </View>
      )}

      {/* Floating Action Button: + Novo Lead */}
      <Pressable
        onPress={() => {
          setCreateError(null);
          setCreateModalOpen(true);
        }}
        style={({ pressed }) => [styles.fab, pressed && styles.fabPressed]}
      >
        <Ionicons name="add" size={22} color="#FFFFFF" />
        <Text style={styles.fabText}>Novo Lead</Text>
      </Pressable>

      {/* Modals */}
      <MoveStageModal
        lead={movingLead}
        submitting={changeStatusMutation.isPending}
        onClose={() => setMovingLead(null)}
        onSelectStage={(status) => {
          if (movingLead) {
            changeStatusMutation.mutate({ id: movingLead.id, status });
          }
        }}
      />

      <CreateLeadModal
        visible={createModalOpen}
        submitting={createLeadMutation.isPending}
        error={createError}
        onClose={() => setCreateModalOpen(false)}
        onSubmit={(payload) => createLeadMutation.mutate(payload)}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: {
    flex: 1,
    backgroundColor: colors.background,
  },
  flex: {
    flex: 1,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 16,
    paddingTop: 8,
    paddingBottom: 10,
  },
  headerLeft: {
    flex: 1,
  },
  eyebrow: {
    fontSize: 11,
    fontWeight: '700',
    color: colors.brand,
    textTransform: 'uppercase',
    letterSpacing: 0.6,
  },
  title: {
    fontSize: 22,
    fontWeight: '800',
    color: colors.slate900,
  },
  toolbar: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 16,
    paddingBottom: 10,
    gap: 8,
  },
  segmented: {
    flexDirection: 'row',
    backgroundColor: colors.slate100,
    borderRadius: 10,
    padding: 3,
    gap: 2,
  },
  segBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 11,
    paddingVertical: 6,
    borderRadius: 8,
  },
  segBtnActive: {
    backgroundColor: colors.surface,
  },
  segText: {
    fontSize: 12,
    fontWeight: '600',
    color: colors.slate500,
  },
  segTextActive: {
    color: colors.brand,
    fontWeight: '700',
  },
  countText: {
    fontSize: 12,
    fontWeight: '600',
    color: colors.slate500,
  },
  stagePillsBar: {
    maxHeight: 42,
    marginBottom: 8,
  },
  stagePillsContainer: {
    paddingHorizontal: 16,
    gap: 8,
    alignItems: 'center',
  },
  stagePill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.slate200,
    borderRadius: 999,
    paddingHorizontal: 11,
    paddingVertical: 6,
  },
  stagePillDot: {
    width: 7,
    height: 7,
    borderRadius: 3.5,
  },
  stagePillText: {
    fontSize: 12,
    fontWeight: '600',
    color: colors.slate700,
  },
  stagePillCount: {
    backgroundColor: colors.slate100,
    borderRadius: 999,
    paddingHorizontal: 6,
    paddingVertical: 1,
    minWidth: 20,
    alignItems: 'center',
  },
  stagePillCountText: {
    fontSize: 11,
    fontWeight: '700',
    color: colors.slate700,
  },
  kanbanContainer: {
    paddingHorizontal: 16,
    paddingBottom: 84,
    gap: COLUMN_GAP,
  },
  column: {
    backgroundColor: colors.slate100,
    borderRadius: 18,
    padding: 10,
    flex: 1,
  },
  columnHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingLeft: 10,
    paddingVertical: 6,
    marginBottom: 8,
    borderLeftWidth: 4,
  },
  columnTitle: {
    fontSize: 15,
    fontWeight: '700',
    color: colors.slate900,
  },
  columnBadge: {
    paddingHorizontal: 9,
    paddingVertical: 2,
    borderRadius: 999,
  },
  columnBadgeText: {
    fontSize: 12,
    fontWeight: '800',
  },
  columnContent: {
    gap: 10,
    paddingBottom: 20,
  },
  emptyCol: {
    alignItems: 'center',
    justifyContent: 'center',
    paddingVertical: 32,
    gap: 8,
  },
  emptyColText: {
    fontSize: 13,
    color: colors.slate400,
    fontWeight: '500',
  },
  searchWrap: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    marginHorizontal: 16,
    marginBottom: 10,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.slate200,
    borderRadius: 12,
    paddingHorizontal: 12,
    paddingVertical: 9,
  },
  searchInput: {
    flex: 1,
    fontSize: 14,
    color: colors.slate900,
  },
  listContent: {
    paddingHorizontal: 16,
    paddingBottom: 90,
    gap: 10,
  },
  center: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
    padding: 24,
  },
  loadingText: {
    fontSize: 14,
    color: colors.slate500,
  },
  errorTitle: {
    fontSize: 15,
    fontWeight: '600',
    color: colors.slate700,
  },
  retryBtn: {
    backgroundColor: colors.brand,
    paddingHorizontal: 16,
    paddingVertical: 10,
    borderRadius: 10,
  },
  retryText: {
    color: '#FFFFFF',
    fontWeight: '700',
    fontSize: 13,
  },
  fab: {
    position: 'absolute',
    right: 16,
    bottom: 16,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    backgroundColor: colors.brand,
    paddingHorizontal: 16,
    paddingVertical: 12,
    borderRadius: 999,
    shadowColor: '#0F172A',
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.2,
    shadowRadius: 8,
    elevation: 5,
  },
  fabPressed: {
    backgroundColor: colors.brandDark,
  },
  fabText: {
    color: '#FFFFFF',
    fontSize: 14,
    fontWeight: '700',
  },
});
