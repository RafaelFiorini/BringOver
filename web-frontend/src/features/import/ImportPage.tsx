import React, { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  AlertCircle,
  ArrowRight,
  FileCode2,
  FileSpreadsheet,
  ShieldAlert,
  Upload,
} from 'lucide-react';
import { ApiError } from '../../api/client';
import { useAuth } from '../auth/AuthContext';
import {
  importSpreadsheet,
  importXmlFeed,
  previewSpreadsheet,
  type ImportReport,
  type SpreadsheetColumnMapping,
  type SpreadsheetPreviewResponse,
} from './importApi';
import { ImportReportCard } from './ImportReportCard';

type ImportTab = 'spreadsheet' | 'xml';

const EMPTY_MAPPING: SpreadsheetColumnMapping = {
  fullNameColumn: null,
  phoneColumn: null,
  emailColumn: null,
  campaignColumn: null,
  propertyInterestTypeColumn: null,
  targetRegionColumn: null,
  budgetMinColumn: null,
  budgetMaxColumn: null,
  externalIdColumn: null,
  defaultCampaignName: null,
  reprocessMode: false,
};

export function ImportPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [tab, setTab] = useState<ImportTab>('spreadsheet');
  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<SpreadsheetPreviewResponse | null>(null);
  const [mapping, setMapping] = useState<SpreadsheetColumnMapping>(EMPTY_MAPPING);
  const [xmlFile, setXmlFile] = useState<File | null>(null);
  const [xmlCampaign, setXmlCampaign] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [report, setReport] = useState<ImportReport | null>(null);

  if (user?.role === 'BROKER') {
    return (
      <div className="max-w-lg bg-white rounded-xl border border-slate-200 p-8 text-center shadow-sm">
        <ShieldAlert className="h-10 w-10 text-amber-500 mx-auto mb-3" />
        <h2 className="text-lg font-semibold text-slate-900">Importação em lote restrita</h2>
        <p className="text-sm text-slate-500 mt-1">
          A carga em massa de planilhas e XML é permitida apenas para <strong>Gerentes</strong> e{' '}
          <strong>Administradores</strong>. Corretores podem cadastrar leads manualmente pela tela de Leads.
        </p>
      </div>
    );
  }

  function resetAll() {
    setSelectedFile(null);
    setPreview(null);
    setMapping(EMPTY_MAPPING);
    setXmlFile(null);
    setXmlCampaign('');
    setError(null);
    setReport(null);
  }

  async function handleSpreadsheetFile(file: File | undefined) {
    if (!file) return;
    setError(null);
    setReport(null);
    setSelectedFile(file);
    setLoading(true);
    try {
      const res = await previewSpreadsheet(file);
      setPreview(res);
      setMapping({
        ...EMPTY_MAPPING,
        ...res.suggestedMapping,
      });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Não foi possível ler a planilha.');
      setSelectedFile(null);
      setPreview(null);
    } finally {
      setLoading(false);
    }
  }

  async function handleRunSpreadsheetImport(e: React.FormEvent) {
    e.preventDefault();
    if (!selectedFile) return;
    setError(null);
    setLoading(true);
    try {
      const res = await importSpreadsheet(selectedFile, mapping);
      setReport(res);
      void queryClient.invalidateQueries({ queryKey: ['leads'] });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Erro ao importar planilha.');
    } finally {
      setLoading(false);
    }
  }

  async function handleRunXmlImport(e: React.FormEvent) {
    e.preventDefault();
    if (!xmlFile) return;
    setError(null);
    setLoading(true);
    try {
      const res = await importXmlFeed(xmlFile, xmlCampaign);
      setReport(res);
      void queryClient.invalidateQueries({ queryKey: ['leads'] });
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Erro ao importar XML.');
    } finally {
      setLoading(false);
    }
  }

  function updateField(field: keyof SpreadsheetColumnMapping, value: string) {
    setMapping((prev) => ({ ...prev, [field]: value || null }));
  }

  const canImportSpreadsheet = Boolean(mapping.fullNameColumn && mapping.phoneColumn && !loading);

  return (
    <div className="space-y-5 max-w-5xl">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Importar Leads em Lote</h1>
        <p className="text-sm text-slate-500">
          Suba planilhas <strong>CSV, XLS ou XLSX</strong> (escolhendo qual coluna é Nome e Telefone) ou feeds{' '}
          <strong>XML</strong> de portais imobiliários.
        </p>
      </div>

      {/* Tabs */}
      <div className="inline-flex rounded-xl border border-slate-200 bg-white p-1 shadow-sm">
        <button
          type="button"
          onClick={() => {
            setTab('spreadsheet');
            resetAll();
          }}
          className={`inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-semibold transition-colors ${
            tab === 'spreadsheet' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          <FileSpreadsheet className="h-4 w-4" />
          Planilha (CSV / XLS / XLSX)
        </button>
        <button
          type="button"
          onClick={() => {
            setTab('xml');
            resetAll();
          }}
          className={`inline-flex items-center gap-2 px-4 py-2 rounded-lg text-sm font-semibold transition-colors ${
            tab === 'xml' ? 'bg-brand-600 text-white' : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          <FileCode2 className="h-4 w-4" />
          Portal XML (ZAP / VivaReal / OLX)
        </button>
      </div>

      {error && (
        <div className="rounded-lg bg-rose-50 border border-rose-200 px-4 py-3 text-sm text-rose-700 flex items-center gap-2">
          <AlertCircle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {report ? (
        <ImportReportCard report={report} onReset={resetAll} />
      ) : tab === 'spreadsheet' ? (
        !preview ? (
          /* Step 1: Upload */
          <label
            onDragOver={(e) => e.preventDefault()}
            onDrop={(e) => {
              e.preventDefault();
              void handleSpreadsheetFile(e.dataTransfer.files?.[0]);
            }}
            className="block bg-white rounded-2xl border-2 border-dashed border-slate-300 hover:border-brand-500 p-12 text-center cursor-pointer transition-colors"
          >
            <input
              type="file"
              accept=".csv,.xls,.xlsx"
              className="hidden"
              onChange={(e) => void handleSpreadsheetFile(e.target.files?.[0])}
            />
            <Upload className="h-10 w-10 text-brand-600 mx-auto mb-3" />
            <p className="text-base font-semibold text-slate-900">
              {loading ? 'Lendo cabeçalhos da planilha...' : 'Arraste sua planilha aqui ou clique para selecionar'}
            </p>
            <p className="text-xs text-slate-500 mt-1">
              Formatos aceitos: <strong>.csv</strong> (vírgula ou ponto-e-vírgula), <strong>.xls</strong> e{' '}
              <strong>.xlsx</strong> (até 15 MB)
            </p>
          </label>
        ) : (
          /* Step 2: Column Mapping + Sample Preview */
          <form onSubmit={handleRunSpreadsheetImport} className="space-y-5">
            <div className="bg-white rounded-xl border border-slate-200 p-5 shadow-sm space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100">
                <div>
                  <h2 className="text-base font-bold text-slate-900">
                    Passo 2: Mapeamento de Colunas ({preview.fileName})
                  </h2>
                  <p className="text-xs text-slate-500">
                    Tipo: <strong>{preview.fileType}</strong> · <strong>{preview.totalDataRows}</strong> linha(s)
                    detectada(s). Confirme qual coluna corresponde a Nome e Telefone.
                  </p>
                </div>
                <button
                  type="button"
                  onClick={resetAll}
                  className="text-xs text-slate-500 hover:text-slate-800 underline"
                >
                  Trocar arquivo
                </button>
              </div>

              {/* Required fields */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 bg-brand-50/60 border border-brand-100 rounded-xl p-4">
                <div>
                  <label className="block text-xs font-bold text-slate-800 mb-1">
                    Coluna de Nome <span className="text-rose-600">*</span>
                  </label>
                  <select
                    required
                    value={mapping.fullNameColumn ?? ''}
                    onChange={(e) => updateField('fullNameColumn', e.target.value)}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  >
                    <option value="">-- Selecione a coluna --</option>
                    {preview.headers.map((h) => (
                      <option key={h} value={h}>
                        {h}
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label className="block text-xs font-bold text-slate-800 mb-1">
                    Coluna de Telefone / WhatsApp <span className="text-rose-600">*</span>
                  </label>
                  <select
                    required
                    value={mapping.phoneColumn ?? ''}
                    onChange={(e) => updateField('phoneColumn', e.target.value)}
                    className="w-full px-3 py-2 rounded-lg border border-slate-300 bg-white text-sm"
                  >
                    <option value="">-- Selecione a coluna --</option>
                    {preview.headers.map((h) => (
                      <option key={h} value={h}>
                        {h}
                      </option>
                    ))}
                  </select>
                </div>
              </div>

              {/* Optional fields */}
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                {(
                  [
                    ['emailColumn', 'E-mail (opcional)'],
                    ['targetRegionColumn', 'Região / Bairro (opcional)'],
                    ['propertyInterestTypeColumn', 'Tipo de Imóvel (opcional)'],
                    ['campaignColumn', 'Campanha (opcional)'],
                    ['budgetMinColumn', 'Orçamento Mín (opcional)'],
                    ['budgetMaxColumn', 'Orçamento Máx / Valor (opcional)'],
                  ] as [Exclude<keyof SpreadsheetColumnMapping, 'reprocessMode'>, string][]
                ).map(([field, label]) => (
                  <div key={field}>
                    <label className="block text-xs font-medium text-slate-600 mb-1">{label}</label>
                    <select
                      value={mapping[field] ?? ''}
                      onChange={(e) => updateField(field, e.target.value)}
                      className="w-full px-2.5 py-2 rounded-lg border border-slate-300 bg-white text-xs"
                    >
                      <option value="">(Ignorar)</option>
                      {preview.headers.map((h) => (
                        <option key={h} value={h}>
                          {h}
                        </option>
                      ))}
                    </select>
                  </div>
                ))}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600 mb-1">
                  Nome da campanha padrão (aplicado quando a planilha não tiver coluna de campanha)
                </label>
                <input
                  type="text"
                  value={mapping.defaultCampaignName ?? ''}
                  onChange={(e) => updateField('defaultCampaignName', e.target.value)}
                  placeholder="Ex.: Base Feirão Imóveis Dez/2026"
                  className="w-full sm:w-96 px-3 py-2 rounded-lg border border-slate-300 text-xs"
                />
              </div>

              {/* Reprocess Mode Toggle */}
              <label className="flex items-start gap-3 rounded-xl border border-indigo-200 bg-indigo-50/70 p-3.5 cursor-pointer">
                <input
                  type="checkbox"
                  checked={Boolean(mapping.reprocessMode)}
                  onChange={(e) =>
                    setMapping((prev) => ({ ...prev, reprocessMode: e.target.checked }))
                  }
                  className="mt-0.5 h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500"
                />
                <div className="text-xs">
                  <div className="font-bold text-slate-900">
                    Modo reprocessamento (não duplicar registros já existentes)
                  </div>
                  <p className="text-slate-600 mt-0.5">
                    Marque ao subir a mesma planilha novamente (ex.: para importar outra coluna como E-mail/Região ou
                    resgatar linhas que deram erro). Leads cujo telefone já existe serão apenas{' '}
                    <strong>enriquecidos nos campos vazios</strong> ou <strong>ignorados</strong>, sem criar duplicados.
                  </p>
                </div>
              </label>

              {/* Sample Table */}
              <div className="space-y-2 pt-2">
                <h3 className="text-xs font-bold uppercase tracking-wider text-slate-500">
                  Pré-visualização (primeiras {preview.sampleRows.length} linhas)
                </h3>
                <div className="overflow-x-auto border border-slate-200 rounded-lg">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-slate-50 border-b border-slate-200">
                      <tr>
                        {preview.headers.map((h) => {
                          const isName = mapping.fullNameColumn === h;
                          const isPhone = mapping.phoneColumn === h;
                          return (
                            <th key={h} className="px-3 py-2 font-semibold text-slate-700 whitespace-nowrap">
                              <div className="flex items-center gap-1.5">
                                <span>{h}</span>
                                {isName && (
                                  <span className="text-[10px] px-1.5 py-0.5 rounded bg-brand-600 text-white">
                                    Nome
                                  </span>
                                )}
                                {isPhone && (
                                  <span className="text-[10px] px-1.5 py-0.5 rounded bg-emerald-600 text-white">
                                    Telefone
                                  </span>
                                )}
                              </div>
                            </th>
                          );
                        })}
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {preview.sampleRows.map((row, idx) => (
                        <tr key={idx}>
                          {preview.headers.map((h) => (
                            <td key={h} className="px-3 py-2 text-slate-600 whitespace-nowrap">
                              {row[h] || '—'}
                            </td>
                          ))}
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>

              <div className="flex justify-end pt-2">
                <button
                  type="submit"
                  disabled={!canImportSpreadsheet}
                  className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-sm font-semibold shadow-sm"
                >
                  {loading ? 'Importando...' : `Importar ${preview.totalDataRows} Lead(s)`}
                  <ArrowRight className="h-4 w-4" />
                </button>
              </div>
            </div>
          </form>
        )
      ) : (
        /* XML Portal Tab */
        <form onSubmit={handleRunXmlImport} className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm space-y-4">
          <div>
            <h2 className="text-base font-bold text-slate-900">Importar Feed XML de Portais</h2>
            <p className="text-xs text-slate-500">
              Compatível com arquivos XML de leads de portais como ZAP, VivaReal e OLX.
            </p>
          </div>

          <input
            type="file"
            accept=".xml"
            required
            onChange={(e) => setXmlFile(e.target.files?.[0] ?? null)}
            className="block w-full text-sm text-slate-600 file:mr-4 file:py-2 file:px-4 file:rounded-lg file:border-0 file:text-xs file:font-semibold file:bg-brand-50 file:text-brand-700 hover:file:bg-brand-100"
          />

          <div>
            <label className="block text-xs font-medium text-slate-600 mb-1">
              Campanha / Portal padrão (opcional)
            </label>
            <input
              type="text"
              value={xmlCampaign}
              onChange={(e) => setXmlCampaign(e.target.value)}
              placeholder="Ex.: ZAP Imóveis"
              className="w-full sm:w-80 px-3 py-2 rounded-lg border border-slate-300 text-xs"
            />
          </div>

          <div className="flex justify-end">
            <button
              type="submit"
              disabled={!xmlFile || loading}
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg bg-brand-600 hover:bg-brand-700 disabled:opacity-50 text-white text-sm font-semibold"
            >
              {loading ? 'Importando XML...' : 'Importar XML'}
              <ArrowRight className="h-4 w-4" />
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
